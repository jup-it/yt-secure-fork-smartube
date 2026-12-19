package com.liskovsoft.sharedutils.prefs;

import android.content.Context;
import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;
import android.util.Base64;

import androidx.annotation.RequiresApi;

import com.liskovsoft.sharedutils.mylogger.Log;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Device-local account credentials. The Android Keystore key cannot be exported by the app. */
@RequiresApi(api = Build.VERSION_CODES.M)
final class SecureAccountStorage {
    private static final String TAG = "SecureAccountStorage";
    private static final String ALIAS = "yt_secure_accounts_v1";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int IV_LENGTH = 12;
    private static final int TAG_BITS = 128;

    private SecureAccountStorage() {
    }

    static String read(Context context, String name) {
        AtomicFile file = accountFile(context, name);
        try {
            byte[] data = Base64.decode(file.readFully(), Base64.NO_WRAP);
            if (data.length < IV_LENGTH + TAG_BITS / 8) {
                return null;
            }
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key(false), new GCMParameterSpec(TAG_BITS, data, 0, IV_LENGTH));
            cipher.updateAAD(name.getBytes(StandardCharsets.UTF_8));
            return new String(cipher.doFinal(data, IV_LENGTH, data.length - IV_LENGTH), StandardCharsets.UTF_8);
        } catch (FileNotFoundException e) {
            return null;
        } catch (GeneralSecurityException | IOException | IllegalArgumentException e) {
            Log.e(TAG, "Unable to read protected account data");
            return null;
        }
    }

    static void write(Context context, String name, String value) {
        AtomicFile file = accountFile(context, name);
        if (value == null || value.isEmpty()) {
            file.delete();
            return;
        }

        FileOutputStream stream = null;
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key(true));
            cipher.updateAAD(name.getBytes(StandardCharsets.UTF_8));
            byte[] iv = cipher.getIV();
            if (iv.length != IV_LENGTH) {
                throw new GeneralSecurityException("Unexpected IV length");
            }
            byte[] encrypted = cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
            byte[] data = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, data, 0, iv.length);
            System.arraycopy(encrypted, 0, data, iv.length, encrypted.length);
            stream = file.startWrite();
            stream.write(Base64.encode(data, Base64.NO_WRAP));
            file.finishWrite(stream);
        } catch (GeneralSecurityException | IOException e) {
            if (stream != null) {
                file.failWrite(stream);
            }
            Log.e(TAG, "Unable to save protected account data");
        }
    }

    private static AtomicFile accountFile(Context context, String name) {
        return new AtomicFile(new File(context.getNoBackupFilesDir(), name + ".encrypted"));
    }

    private static SecretKey key(boolean create) throws GeneralSecurityException, IOException {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (store.containsAlias(ALIAS)) {
            return (SecretKey) store.getKey(ALIAS, null);
        }
        if (!create) {
            throw new GeneralSecurityException("Account key unavailable");
        }
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build());
        return generator.generateKey();
    }
}

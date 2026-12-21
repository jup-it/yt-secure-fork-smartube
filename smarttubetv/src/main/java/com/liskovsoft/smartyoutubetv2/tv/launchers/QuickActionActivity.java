package com.liskovsoft.smartyoutubetv2.tv.launchers;

import android.content.Intent;
import android.os.Bundle;

import com.liskovsoft.smartyoutubetv2.common.misc.MotherActivity;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;

/** External TV shortcuts may open a fixed section, subject to the app's master password. */
public abstract class QuickActionActivity extends MotherActivity {
    @Override
    protected final void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (GeneralData.instance(this).getMasterPassword() != null) {
            Intent launch = getPackageManager().getLaunchIntentForPackage(getPackageName());
            if (launch != null) startActivity(launch);
        } else {
            openSection();
        }
        finish();
    }

    protected abstract void openSection();
}

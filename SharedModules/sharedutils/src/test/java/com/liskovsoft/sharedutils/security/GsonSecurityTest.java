package com.liskovsoft.sharedutils.security;

import com.google.gson.Gson;
import com.google.gson.internal.LinkedTreeMap;
import com.google.gson.reflect.TypeToken;

import org.junit.Test;

import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Type;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class GsonSecurityTest {
    @Test
    public void javaDeserializationOfInternalMapIsRejected() throws Exception {
        Method readObject = LinkedTreeMap.class.getDeclaredMethod("readObject", ObjectInputStream.class);
        readObject.setAccessible(true);
        try {
            readObject.invoke(new LinkedTreeMap<String, String>(), (Object) null);
            fail("Direct Java deserialization must be rejected");
        } catch (InvocationTargetException exception) {
            assertTrue(exception.getCause() instanceof InvalidObjectException);
        }
    }

    @Test
    public void normalJsonMapRoundTripStillWorks() {
        Gson gson = new Gson();
        Map<String, String> original = new LinkedHashMap<>();
        original.put("title", "YT Secure");
        original.put("state", "ready");

        Type mapType = new TypeToken<Map<String, String>>() { }.getType();
        Map<String, String> decoded = gson.fromJson(gson.toJson(original), mapType);
        assertEquals(original, decoded);
    }
}

package com.script.bible;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/** Index of the reading library (NT apocrypha, church fathers): groups -> authors -> works -> parts. */
final class Library {
    private Library() {}

    private static JSONArray groups;

    static synchronized JSONArray groups(Context c) {
        if (groups != null) return groups;
        try {
            groups = new JSONObject(readAsset(c, "library/index.json")).getJSONArray("groups");
        } catch (Exception e) {
            groups = new JSONArray();
        }
        return groups;
    }

    static String readAsset(Context c, String path) throws java.io.IOException {
        InputStream in = c.getAssets().open(path);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        } finally {
            in.close();
        }
    }
}

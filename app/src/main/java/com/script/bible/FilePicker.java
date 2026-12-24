package com.script.bible;

import android.app.Activity;
import android.content.DialogInterface;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** Minimal folder browser that lists subfolders and .ttf/.otf files. Works on Android 4.0 (no system picker there). */
final class FilePicker {
    private FilePicker() {}

    interface Listener {
        void onFile(File f);
    }

    static void show(final Activity a, final File dir, final Listener l) {
        File[] kids = dir.listFiles();
        if (kids == null) {
            Toast.makeText(a, "Cannot read this folder", Toast.LENGTH_SHORT).show();
            return;
        }
        Arrays.sort(kids, new Comparator<File>() {
            @Override
            public int compare(File x, File y) {
                if (x.isDirectory() != y.isDirectory()) return x.isDirectory() ? -1 : 1;
                return x.getName().compareToIgnoreCase(y.getName());
            }
        });
        List<String> labels = new ArrayList<String>();
        final List<File> targets = new ArrayList<File>();
        File parent = dir.getParentFile();
        if (parent != null) {
            labels.add(".. (up)");
            targets.add(parent);
        }
        for (int i = 0; i < kids.length; i++) {
            File f = kids[i];
            String n = f.getName();
            if (f.isDirectory()) {
                if (n.startsWith(".")) continue;
                labels.add(n + "/");
                targets.add(f);
            } else {
                String low = n.toLowerCase();
                if (low.endsWith(".ttf") || low.endsWith(".otf")) {
                    labels.add(n);
                    targets.add(f);
                }
            }
        }
        Ui.dialog(a).setTitle(dir.getPath())
                .setItems(labels.toArray(new String[labels.size()]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        File t = targets.get(which);
                        if (t.isDirectory()) show(a, t, l);
                        else l.onFile(t);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}

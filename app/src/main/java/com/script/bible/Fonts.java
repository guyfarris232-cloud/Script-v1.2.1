package com.script.bible;

import android.content.Context;
import android.graphics.Typeface;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Fonts: bundled ones (assets/fonts/*.ttf|otf), imported ones (app files dir), and system ones.
 * Ids: "asset:fonts/X.ttf", "file:X.ttf", "sys:serif" | "sys:sans" | "sys:mono".
 * To bundle another font, just drop the file into app/src/main/assets/fonts/.
 */
final class Fonts {
    private Fonts() {}

    static final class Entry {
        final String id, name;

        Entry(String id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    private static final Map<String, Typeface> faces = new HashMap<String, Typeface>();
    private static final Map<String, FontCoverage> coverage = new HashMap<String, FontCoverage>();
    private static final Set<String> coverageTried = new HashSet<String>();

    private static boolean isFontName(String n) {
        String l = n.toLowerCase();
        return l.endsWith(".ttf") || l.endsWith(".otf");
    }

    static File dir(Context c) {
        File d = new File(c.getFilesDir(), "fonts");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private static String[] bundled(Context c) {
        try {
            String[] all = c.getAssets().list("fonts");
            List<String> out = new ArrayList<String>();
            if (all != null) {
                for (int i = 0; i < all.length; i++) {
                    if (isFontName(all[i])) out.add(all[i]);
                }
            }
            String[] r = out.toArray(new String[out.size()]);
            Arrays.sort(r);
            return r;
        } catch (IOException e) {
            return new String[0];
        }
    }

    private static String pretty(String file) {
        int dot = file.lastIndexOf('.');
        String s = dot > 0 ? file.substring(0, dot) : file;
        return s.replace('_', ' ').replace('-', ' ');
    }

    static List<Entry> list(Context c) {
        List<Entry> out = new ArrayList<Entry>();
        String[] b = bundled(c);
        for (int i = 0; i < b.length; i++) out.add(new Entry("asset:fonts/" + b[i], pretty(b[i])));
        File[] mine = dir(c).listFiles();
        if (mine != null) {
            Arrays.sort(mine);
            for (int i = 0; i < mine.length; i++) {
                if (isFontName(mine[i].getName())) {
                    out.add(new Entry("file:" + mine[i].getName(), pretty(mine[i].getName()) + " (imported)"));
                }
            }
        }
        out.add(new Entry("sys:serif", "System serif"));
        out.add(new Entry("sys:sans", "System sans"));
        out.add(new Entry("sys:mono", "System monospace"));
        return out;
    }

    /** Styrene if bundled (preferring a text weight over Black), else the first bundled font, else serif. */
    static String defaultId(Context c) {
        String[] b = bundled(c);
        String[] weights = {"regular", "book", "roman", "medium", "light"};
        for (int w = 0; w < weights.length; w++) {
            for (int i = 0; i < b.length; i++) {
                String l = b[i].toLowerCase();
                if (l.contains("styrene") && l.contains(weights[w])) return "asset:fonts/" + b[i];
            }
        }
        for (int i = 0; i < b.length; i++) {
            if (b[i].toLowerCase().contains("styrene")) return "asset:fonts/" + b[i];
        }
        if (b.length > 0) return "asset:fonts/" + b[0];
        return "sys:serif";
    }

    /** Font for Persian / Arabic text: B Nazanin if bundled, else null (the normal font is then used). */
    static String rtlDefaultId(Context c) {
        String[] b = bundled(c);
        for (int i = 0; i < b.length; i++) {
            if (b[i].toLowerCase().contains("nazanin")) return "asset:fonts/" + b[i];
        }
        return null;
    }

    static boolean exists(Context c, String id) {
        if (id == null) return false;
        List<Entry> l = list(c);
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i).id.equals(id)) return true;
        }
        return false;
    }

    static String nameOf(Context c, String id) {
        List<Entry> l = list(c);
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i).id.equals(id)) return l.get(i).name;
        }
        return id;
    }

    static boolean isSystem(String id) {
        return id.startsWith("sys:");
    }

    static synchronized Typeface load(Context c, String id) {
        Typeface t = faces.get(id);
        if (t != null) return t;
        try {
            if (id.startsWith("asset:")) {
                t = Typeface.createFromAsset(c.getAssets(), id.substring(6));
            } else if (id.startsWith("file:")) {
                t = Typeface.createFromFile(new File(dir(c), id.substring(5)));
            } else if (id.equals("sys:sans")) {
                t = Typeface.SANS_SERIF;
            } else if (id.equals("sys:mono")) {
                t = Typeface.MONOSPACE;
            } else {
                t = Typeface.SERIF;
            }
        } catch (RuntimeException e) {
            t = null;
        }
        if (t == null) t = Typeface.SERIF;
        faces.put(id, t);
        return t;
    }

    /** Glyph coverage of a bundled/imported font, or null if unknown (then nothing is substituted). */
    static synchronized FontCoverage coverage(Context c, String id) {
        if (isSystem(id)) return null;
        if (coverageTried.contains(id)) return coverage.get(id);
        coverageTried.add(id);
        try {
            InputStream in;
            if (id.startsWith("asset:")) in = c.getAssets().open(id.substring(6));
            else in = new FileInputStream(new File(dir(c), id.substring(5)));
            FontCoverage fc = FontCoverage.parse(readAll(in));
            if (fc != null) coverage.put(id, fc);
            return fc;
        } catch (IOException e) {
            return null;
        }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > 40 * 1024 * 1024) throw new IOException("File too large for a font");
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    /** Copies a font into the app's private storage. Returns its id. */
    static synchronized String importStream(Context c, InputStream in, String suggestedName) throws IOException {
        byte[] d = readAll(in);
        if (d.length < 12) throw new IOException("Not a font file");
        boolean otf = d[0] == 'O' && d[1] == 'T' && d[2] == 'T' && d[3] == 'O';
        boolean ttf = (d[0] == 0 && d[1] == 1 && d[2] == 0 && d[3] == 0)
                || (d[0] == 't' && d[1] == 'r' && d[2] == 'u' && d[3] == 'e');
        if (!otf && !ttf) throw new IOException("Not a TTF/OTF font file");

        String base = suggestedName == null ? "font" : suggestedName;
        int slash = Math.max(base.lastIndexOf('/'), base.lastIndexOf('\\'));
        if (slash >= 0) base = base.substring(slash + 1);
        int dot = base.lastIndexOf('.');
        if (dot > 0) base = base.substring(0, dot);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < base.length(); i++) {
            char ch = base.charAt(i);
            boolean ok = (ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z') || (ch >= '0' && ch <= '9')
                    || ch == '.' || ch == '_' || ch == '-' || ch == ' ';
            sb.append(ok ? ch : '_');
        }
        String name = sb.toString().trim();
        if (name.length() == 0) name = "font";
        name = name + (otf ? ".otf" : ".ttf");

        FileOutputStream out = new FileOutputStream(new File(dir(c), name));
        try {
            out.write(d);
        } finally {
            out.close();
        }
        String id = "file:" + name;
        faces.remove(id);
        coverage.remove(id);
        coverageTried.remove(id);
        return id;
    }
}

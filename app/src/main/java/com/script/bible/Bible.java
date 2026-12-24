package com.script.bible;

import android.content.Context;
import android.util.JsonReader;
import android.util.JsonToken;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads the Bible straight from the JSON files in assets. Nothing is imported or copied:
 * a book file is parsed the moment it is opened (and the last few books are kept in memory).
 *
 * Verse entry format: [num, text, links?, note?]
 *   num  > 0 verse, 0 = section heading, -1/-2 = psalm title / parallel-passage line
 *   links = [[start, end, "Book C:V"], ...]   (character range of the quoted words)
 *   note  = ["Book C:V", "explanation"]
 */
public final class Bible {
    private Bible() {}

    public static final class Link {
        public int start, end;
        public String label;
    }

    public static final class Verse {
        public int num;
        public String text = "";
        public Link[] links = new Link[0];
        public String noteLabel, noteText;
    }

    public static final class Trans {
        public final String id, name, lang;
        public final boolean rtl;

        Trans(String id, String name, String lang) {
            this.id = id;
            this.name = name;
            this.lang = lang == null ? "en" : lang;
            this.rtl = this.lang.equals("fa") || this.lang.equals("ar") || this.lang.equals("he")
                    || this.lang.equals("ur");
        }
    }

    // ---------------------------------------------------------------- translations

    private static List<Trans> trans;

    /** Translations listed in assets/translations.json (v2 can just add entries + folders). */
    public static synchronized List<Trans> translations(Context c) {
        if (trans != null) return trans;
        List<Trans> list = new ArrayList<Trans>();
        JsonReader r = null;
        try {
            r = new JsonReader(new InputStreamReader(c.getAssets().open("translations.json"), "UTF-8"));
            r.beginObject();
            while (r.hasNext()) {
                String n = r.nextName();
                if (n.equals("translations")) {
                    r.beginArray();
                    while (r.hasNext()) {
                        String id = null, name = null, lang = null;
                        r.beginObject();
                        while (r.hasNext()) {
                            String k = r.nextName();
                            if (k.equals("id")) id = r.nextString();
                            else if (k.equals("name")) name = r.nextString();
                            else if (k.equals("lang")) lang = r.nextString();
                            else r.skipValue();
                        }
                        r.endObject();
                        if (id != null) list.add(new Trans(id, name == null ? id : name, lang));
                    }
                    r.endArray();
                } else {
                    r.skipValue();
                }
            }
            r.endObject();
        } catch (Exception e) {
            list.clear();
        } finally {
            if (r != null) {
                try {
                    r.close();
                } catch (IOException ignored) {
                }
            }
        }
        if (list.isEmpty()) {
            list.add(new Trans("niv", "NIV", "en"));
            list.add(new Trans("ehv", "EHV", "en"));
        }
        trans = list;
        return list;
    }

    public static Trans trans(Context c, String id) {
        List<Trans> l = translations(c);
        for (Trans t : l) {
            if (t.id.equals(id)) return t;
        }
        return l.get(0);
    }

    public static String transName(Context c, String id) {
        for (Trans t : translations(c)) {
            if (t.id.equals(id)) return t.name;
        }
        return id;
    }

    // ---------------------------------------------------------------- books

    private static final Map<String, Verse[][]> cache = new LinkedHashMap<String, Verse[][]>(8, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Verse[][]> eldest) {
            return size() > 4;
        }
    };

    /** Verses of one chapter (chapter is 1-based). Empty array if missing. */
    public static synchronized Verse[] chapter(Context c, String transId, int book, int chapter) throws IOException {
        String key = transId + "/" + book;
        Verse[][] chapters = cache.get(key);
        if (chapters == null) {
            chapters = readBook(c, transId, book);
            cache.put(key, chapters);
        }
        if (chapter < 1 || chapter > chapters.length) return new Verse[0];
        return chapters[chapter - 1];
    }

    private static Verse[][] readBook(Context c, String transId, int book) throws IOException {
        InputStream in = c.getAssets().open(transId + "/" + Books.IDS[book] + ".json");
        JsonReader r = new JsonReader(new BufferedReader(new InputStreamReader(in, "UTF-8"), 16384));
        try {
            List<Verse[]> chapters = new ArrayList<Verse[]>();
            r.beginObject();
            while (r.hasNext()) {
                String name = r.nextName();
                if (name.equals("chapters")) {
                    r.beginArray();
                    while (r.hasNext()) chapters.add(readChapter(r));
                    r.endArray();
                } else {
                    r.skipValue();
                }
            }
            r.endObject();
            return chapters.toArray(new Verse[chapters.size()][]);
        } finally {
            r.close();
        }
    }

    private static Verse[] readChapter(JsonReader r) throws IOException {
        List<Verse> verses = new ArrayList<Verse>();
        r.beginObject();
        while (r.hasNext()) {
            String name = r.nextName();
            if (name.equals("b")) {
                r.beginArray();
                while (r.hasNext()) verses.add(readVerse(r));
                r.endArray();
            } else {
                r.skipValue();
            }
        }
        r.endObject();
        return verses.toArray(new Verse[verses.size()]);
    }

    private static Verse readVerse(JsonReader r) throws IOException {
        Verse v = new Verse();
        r.beginArray();
        v.num = r.nextInt();
        v.text = r.nextString();
        int idx = 2;
        while (r.hasNext()) {
            if (idx == 2 && r.peek() == JsonToken.BEGIN_ARRAY) {
                List<Link> links = new ArrayList<Link>();
                r.beginArray();
                while (r.hasNext()) {
                    Link l = new Link();
                    int n = 0;
                    r.beginArray();
                    while (r.hasNext()) {
                        JsonToken t = r.peek();
                        if (t == JsonToken.NUMBER) {
                            int x = r.nextInt();
                            if (n == 0) l.start = x;
                            else l.end = x;
                            n++;
                        } else if (t == JsonToken.STRING) {
                            l.label = r.nextString();
                        } else {
                            r.skipValue();
                        }
                    }
                    r.endArray();
                    if (l.label != null) links.add(l);
                }
                r.endArray();
                v.links = links.toArray(new Link[links.size()]);
            } else if (idx == 3 && r.peek() == JsonToken.BEGIN_ARRAY) {
                int n = 0;
                r.beginArray();
                while (r.hasNext()) {
                    if (r.peek() == JsonToken.STRING) {
                        String s = r.nextString();
                        if (n == 0) v.noteLabel = s;
                        else if (n == 1) v.noteText = s;
                        n++;
                    } else {
                        r.skipValue();
                    }
                }
                r.endArray();
            } else {
                r.skipValue();
            }
            idx++;
        }
        r.endArray();
        return v;
    }

    // ---------------------------------------------------------------- library documents

    /** One library text (a work or a part of it): chapters with an optional title each. */
    public static final class Doc {
        public String[] titles = new String[0];
        public Verse[][] chapters = new Verse[0][];
    }

    private static final Map<String, Doc> docCache = new LinkedHashMap<String, Doc>(4, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Doc> eldest) {
            return size() > 2;
        }
    };

    /** Library file ("library/0001.json"): {"chapters":[{"t":title,"b":[[n,text],...]}]}. */
    public static synchronized Doc doc(Context c, String path) throws IOException {
        Doc d = docCache.get(path);
        if (d != null) return d;
        InputStream in = c.getAssets().open(path);
        JsonReader r = new JsonReader(new BufferedReader(new InputStreamReader(in, "UTF-8"), 16384));
        try {
            List<Verse[]> chapters = new ArrayList<Verse[]>();
            List<String> titles = new ArrayList<String>();
            r.beginObject();
            while (r.hasNext()) {
                String name = r.nextName();
                if (name.equals("chapters")) {
                    r.beginArray();
                    while (r.hasNext()) {
                        String t = null;
                        List<Verse> vs = new ArrayList<Verse>();
                        r.beginObject();
                        while (r.hasNext()) {
                            String k = r.nextName();
                            if (k.equals("t") && r.peek() == JsonToken.STRING) {
                                t = r.nextString();
                            } else if (k.equals("b")) {
                                r.beginArray();
                                while (r.hasNext()) vs.add(readVerse(r));
                                r.endArray();
                            } else {
                                r.skipValue();
                            }
                        }
                        r.endObject();
                        titles.add(t);
                        chapters.add(vs.toArray(new Verse[vs.size()]));
                    }
                    r.endArray();
                } else {
                    r.skipValue();
                }
            }
            r.endObject();
            d = new Doc();
            d.titles = titles.toArray(new String[titles.size()]);
            d.chapters = chapters.toArray(new Verse[chapters.size()][]);
            docCache.put(path, d);
            return d;
        } finally {
            r.close();
        }
    }

    // ---------------------------------------------------------------- preview text

    /** Text of the verse(s) a reference points to, for the preview popup. */
    public static String rangeText(Context c, String transId, RefParser.Ref ref) {
        try {
            Verse[] vs = chapter(c, transId, ref.book, ref.chapter);
            StringBuilder sb = new StringBuilder();
            int count = 0;
            boolean multi = ref.verse == 0 || ref.verseEnd > ref.verse;
            for (int i = 0; i < vs.length; i++) {
                Verse v = vs[i];
                if (v.num <= 0) continue;
                boolean in = ref.verse == 0 ? count < 3 : (v.num >= ref.verse && v.num <= ref.verseEnd);
                if (!in) continue;
                if (sb.length() > 0) sb.append("\n");
                if (multi) sb.append(v.num).append(' ');
                sb.append(v.text);
                count++;
                if (sb.length() > 700) {
                    sb.append(" ...");
                    break;
                }
            }
            if (sb.length() == 0) return "(passage not found in this translation)";
            return sb.toString();
        } catch (IOException e) {
            return "(could not read this book)";
        }
    }
}

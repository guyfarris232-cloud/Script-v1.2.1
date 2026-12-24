package com.script.bible;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parses Bible references such as "John 3:16", "1 Cor 13", "Genesis 10:21-31; 11:10-26". No Android deps. */
public final class RefParser {
    private RefParser() {}

    /** chapter is 1-based. verse 0 means "whole chapter". verseEnd >= verse. */
    public static final class Ref {
        public final int book, chapter, verse, verseEnd;

        public Ref(int book, int chapter, int verse, int verseEnd) {
            this.book = book;
            this.chapter = chapter;
            this.verse = verse;
            this.verseEnd = verseEnd < verse ? verse : verseEnd;
        }
    }

    /** A reference found inside free text, with its character range. */
    public static final class Found {
        public final int start, end;
        public final Ref ref;

        Found(int start, int end, Ref ref) {
            this.start = start;
            this.end = end;
            this.ref = ref;
        }
    }

    private static String[] normNames;

    private static String norm(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (Character.isLetterOrDigit(ch)) sb.append(Character.toLowerCase(ch));
        }
        return sb.toString();
    }

    private static synchronized void init() {
        if (normNames != null) return;
        String[] n = new String[Books.NAMES.length];
        for (int i = 0; i < n.length; i++) n[i] = norm(Books.NAMES[i]);
        normNames = n;
    }

    /** Exact (case/space-insensitive) book name, plus a couple of aliases. -1 if none. */
    public static int bookExact(String name) {
        init();
        String n = norm(name);
        if (n.equals("psalm")) n = "psalms";
        else if (n.equals("songofsolomon") || n.equals("canticles")) n = "songofsongs";
        for (int i = 0; i < normNames.length; i++) {
            if (normNames[i].equals(n)) return i;
        }
        return -1;
    }

    /** Exact name, or a unique prefix ("gen", "1cor", "rom"). -1 if none or ambiguous. */
    public static int bookLoose(String name) {
        int e = bookExact(name);
        if (e >= 0) return e;
        String n = norm(name);
        if (n.length() == 0) return -1;
        int found = -1;
        for (int i = 0; i < normNames.length; i++) {
            if (normNames[i].startsWith(n)) {
                if (found >= 0) return -1;
                found = i;
            }
        }
        return found;
    }

    private static final Pattern FULL = Pattern.compile(
            "^\\s*((?:[1-3]\\s*)?[A-Za-z][A-Za-z ]*?)\\s*(\\d+)\\s*(?:[:.]\\s*(\\d+)\\s*(?:[-\\u2013]\\s*(\\d+))?)?\\s*$");
    private static final Pattern BOOK_ONLY = Pattern.compile(
            "^\\s*((?:[1-3]\\s*)?[A-Za-z][A-Za-z ]*?)\\s*$");

    /** Parse user input. Returns null if the book or chapter is not valid. */
    public static Ref parse(String s) {
        if (s == null) return null;
        Matcher m = FULL.matcher(s);
        if (m.matches()) {
            int b = bookLoose(m.group(1));
            if (b < 0) return null;
            int c = Integer.parseInt(m.group(2));
            if (Books.CHAPTERS[b] == 1 && m.group(3) == null) {
                // "Jude 5" / "Jude 3-5" on a one-chapter book means verses, not chapters
                return new Ref(b, 1, c, c);
            }
            if (c < 1 || c > Books.CHAPTERS[b]) return null;
            int v = m.group(3) == null ? 0 : Integer.parseInt(m.group(3));
            int ve = m.group(4) == null ? v : Integer.parseInt(m.group(4));
            return new Ref(b, c, v, ve);
        }
        m = BOOK_ONLY.matcher(s);
        if (m.matches()) {
            int b = bookLoose(m.group(1));
            if (b < 0) return null;
            return new Ref(b, 1, 0, 0);
        }
        return null;
    }

    // [Book ]chapter[:verse[-verse]]   (a bare number with no book and no colon is ignored)
    private static final Pattern FIND = Pattern.compile(
            "(?:((?:[1-3] )?[A-Z][a-z]+(?: of [A-Z][a-z]+)?)\\s)?(\\d+)(?::(\\d+)(?:[-\\u2013](\\d+))?)?");

    /** Find references in free text. A reference without a book reuses the previous book. */
    public static List<Found> findAll(String text) {
        List<Found> out = new ArrayList<Found>();
        if (text == null) return out;
        Matcher m = FIND.matcher(text);
        int last = -1;
        int pos = 0;
        while (pos <= text.length() && m.find(pos)) {
            pos = m.end();
            int b;
            if (m.group(1) != null) {
                b = bookExact(m.group(1));
                if (b < 0) {
                    pos = m.start(2); // e.g. "Compare 1 Chronicles 8:29": retry from the number
                    continue;
                }
                last = b;
            } else {
                if (m.group(3) == null) continue; // bare number
                b = last;
            }
            if (b < 0) continue;
            int c = Integer.parseInt(m.group(2));
            if (c < 1 || c > Books.CHAPTERS[b]) continue;
            int v = m.group(3) == null ? 0 : Integer.parseInt(m.group(3));
            int ve = m.group(4) == null ? v : Integer.parseInt(m.group(4));
            out.add(new Found(m.start(), m.end(), new Ref(b, c, v, ve)));
        }
        return out;
    }

    /** "John 3:16-18" style label. */
    public static String label(Ref r) {
        String s = Books.NAMES[r.book] + " " + r.chapter;
        if (r.verse > 0) {
            s += ":" + r.verse;
            if (r.verseEnd > r.verse) s += "-" + r.verseEnd;
        }
        return s;
    }
}

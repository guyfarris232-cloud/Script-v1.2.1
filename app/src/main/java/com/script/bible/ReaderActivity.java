package com.script.bible;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.text.Layout;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.Layout.Alignment;
import android.text.style.AlignmentSpan;
import android.text.TextPaint;
import android.text.method.LinkMovementMethod;
import android.text.style.BackgroundColorSpan;
import android.text.style.ClickableSpan;
import android.text.style.MetricAffectingSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * The reader. One chapter per screen, paged (no smooth scrolling) for e-ink.
 * Underlined words are cross-references: tap -> preview -> Go. Back returns to where you were.
 */
public class ReaderActivity extends Activity {
    private static final int FLAGS = Spannable.SPAN_EXCLUSIVE_EXCLUSIVE;
    private static final int REQ_FONT = 77;

    private SharedPreferences sp;
    private int book, chapter;
    private int targetVerse, targetEnd;
    private boolean highlight;
    private boolean toEnd;       // open the chapter on its last page (going backwards)
    private String transId;

    // display options (all saved)
    private float textSize;
    private boolean perLine;     // verse mode: one verse per line
    private boolean plain;       // plain text: no verse numbers, verses run together
    private boolean headings;    // show section headings / psalm titles / parallel passages
    private boolean hideTop;     // hide the status bar and the top button row
    private boolean hideBottom;  // bottom row shows only "Menu"
    private boolean zeroMargin;  // text touches all four screen edges
    private String fontId;      // font for left-to-right translations
    private String fontRtl;     // font for Persian / Arabic (B Nazanin by default)
    private boolean rtl;        // current translation is written right to left
    private boolean docMode;    // reading a library text (apocrypha / church fathers), not the Bible
    private String docTitle;
    private Bible.Doc docData;
    private String lang = "en";
    private Typeface face;
    private FontCoverage coverage;

    /** Page-turn direction: right-to-left translations turn pages the other way. */
    private boolean ltr() {
        return !rtl;
    }

    private Bible.Verse[] verses = new Bible.Verse[0];
    private int[] entryStart = new int[0];
    private int targetOffset = -1;

    // pagination: the chapter is cut into fixed pages that exactly fill the screen. No scrolling.
    private SpannableStringBuilder full;
    private int[] pageStart = new int[0], pageEnd = new int[0];
    private int page;
    private int anchor;                         // character offset to keep in view when repaginating
    private int pagW, pagH, pagPadL, pagPadT;   // size the pages were cut for

    private TextView tv, titleBtn, transBtn, pageLabel;
    private FrameLayout pageArea;
    private View topBar, bottomSpacer;
    private View[] bottomExtras = new View[0]; // bottom buttons that disappear in "Menu only" mode
    private TextView settingsFontBtn; // the Font button inside the settings dialog (if it was opened)

    // ------------------------------------------------------------------ lifecycle

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sp = getSharedPreferences("script", Context.MODE_PRIVATE);

        Intent in = getIntent();
        String docPath = in.getStringExtra("doc");
        docMode = docPath != null;
        if (docMode) {
            docTitle = in.getStringExtra("docTitle");
            if (docTitle == null) docTitle = "";
            try {
                docData = Bible.doc(this, docPath);
            } catch (IOException e) {
                docData = null;
            }
            book = 0;
            chapter = in.getIntExtra("chapter", 1);
            if (docData == null || chapter < 1 || chapter > docData.chapters.length) chapter = 1;
        } else {
            book = in.getIntExtra("book", sp.getInt("book", 0));
            chapter = in.getIntExtra("chapter", sp.getInt("chapter", 1));
            if (book < 0 || book >= Books.IDS.length) book = 0;
            if (chapter < 1 || chapter > Books.CHAPTERS[book]) chapter = 1;
        }
        targetVerse = in.getIntExtra("verse", 0);
        targetEnd = in.getIntExtra("verseEnd", targetVerse);
        highlight = in.getBooleanExtra("hl", false);

        List<Bible.Trans> list = Bible.translations(this);
        transId = sp.getString("trans", list.get(0).id);
        boolean known = false;
        for (Bible.Trans t : list) {
            if (t.id.equals(transId)) known = true;
        }
        if (!known) transId = list.get(0).id;

        textSize = sp.getFloat("size", 25f);
        perLine = sp.getBoolean("perline", false);
        plain = sp.getBoolean("plain", true);
        headings = sp.getBoolean("headings", true);
        if (sp.contains("hidetop")) {
            hideTop = sp.getBoolean("hidetop", true);
            hideBottom = sp.getBoolean("hidebottom", false);
            zeroMargin = sp.getBoolean("nomargin", false);
        } else if (sp.contains("full")) {
            // older version had one "Full screen" switch = hidden top bar + zero margins
            hideTop = sp.getBoolean("full", false);
            zeroMargin = hideTop;
            hideBottom = false;
        } else {
            // first run: top and status bar hidden, all bottom buttons, normal margins
            hideTop = true;
            hideBottom = false;
            zeroMargin = false;
        }
        fontId = sp.getString("font", null);
        if (!Fonts.exists(this, fontId)) fontId = Fonts.defaultId(this);
        fontRtl = sp.getString("fontrtl", null);
        if (!Fonts.exists(this, fontRtl)) fontRtl = Fonts.rtlDefaultId(this);
        Bible.Trans cur = Bible.trans(this, transId);
        rtl = cur.rtl;
        lang = cur.lang;
        if (docMode) { // library texts are English: left to right, normal font
            rtl = false;
            lang = "en";
        }
        updateFace();

        buildUi();
        render();
    }

    @Override
    protected void onPause() {
        super.onPause();
        SharedPreferences.Editor ed = sp.edit();
        if (!docMode) ed.putInt("book", book).putInt("chapter", chapter).putInt("verse", topVerse());
        ed.putString("trans", transId)
                .putFloat("size", textSize)
                .putBoolean("perline", perLine)
                .putBoolean("plain", plain)
                .putBoolean("headings", headings)
                .putBoolean("hidetop", hideTop)
                .putBoolean("hidebottom", hideBottom)
                .putBoolean("nomargin", zeroMargin)
                .putString("font", fontId)
                .putString("fontrtl", fontRtl)
                .commit();
    }

    // ------------------------------------------------------------------ UI

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);

        // top bar (hidden in full screen)
        LinearLayout top = new LinearLayout(this);
        topBar = top;
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.addView(Ui.button(this, "Books", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                goBooks();
            }
        }), Ui.weight(this, 1.1f));
        titleBtn = Ui.button(this, "", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openChapterPicker();
            }
        });
        top.addView(titleBtn, Ui.weight(this, 2.2f));
        transBtn = Ui.button(this, "", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickTranslation();
            }
        });
        top.addView(transBtn, Ui.weight(this, 1));
        top.addView(Ui.button(this, "Go", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Ui.askRef(ReaderActivity.this);
            }
        }), Ui.weight(this, 0.9f));
        top.addView(Ui.button(this, "Aa", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showSettings();
            }
        }), Ui.weight(this, 0.9f));
        root.addView(top, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // text: one fixed page at a time, no scrolling
        pageArea = new PageFrame(this);
        tv = new TextView(this);
        tv.setTextColor(Color.BLACK);
        applyDirection();
        tv.setHighlightColor(0xFFBBBBBB);
        tv.setMovementMethod(LinkMovementMethod.getInstance());
        pageArea.addView(tv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(pageArea, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // bottom bar (always visible)
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        bottomSpacer = new View(this); // pushes Menu to the right when it is the only button
        bottom.addView(bottomSpacer, Ui.weight(this, 3.5f));
        TextView backBtn = Ui.button(this, "Back", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        bottom.addView(backBtn, Ui.weight(this, 1));
        TextView prevBtn = Ui.button(this, "< Page", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                turn(ltr() ? -1 : 1);
            }
        });
        bottom.addView(prevBtn, Ui.weight(this, 1.2f));
        pageLabel = Ui.label(this, "", 14);
        pageLabel.setGravity(Gravity.CENTER);
        bottom.addView(pageLabel, Ui.weight(this, 1));
        TextView nextBtn = Ui.button(this, "Page >", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                turn(ltr() ? 1 : -1);
            }
        });
        bottom.addView(nextBtn, Ui.weight(this, 1.2f));
        bottomExtras = new View[] {backBtn, prevBtn, pageLabel, nextBtn};
        bottom.addView(Ui.button(this, "Menu", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showMenu();
            }
        }), Ui.weight(this, 1));
        root.addView(bottom, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(root);
        applyChrome();

        // Whenever the page area changes size (first layout, full screen, rotation), cut the pages again.
        tv.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
            @Override
            public void onGlobalLayout() {
                if (full != null && sizeChanged()) {
                    tv.post(new Runnable() {
                        @Override
                        public void run() {
                            if (sizeChanged()) {
                                if (pagW > 0 && pageStart.length > 0) anchor = pageStart[page];
                                layoutPages();
                            }
                        }
                    });
                }
            }
        });
    }

    private boolean sizeChanged() {
        int w = tv.getWidth(), h = tv.getHeight();
        if (w <= 0 || h <= 0) return false;
        return w != pagW || h != pagH || tv.getPaddingLeft() != pagPadL || tv.getPaddingTop() != pagPadT;
    }

    /**
     * Screen furniture, each part independent:
     * hideTop = no status bar and no top button row, hideBottom = only "Menu" at the bottom,
     * zeroMargin = text touches all four edges. Pages are re-cut automatically when the size changes.
     */
    private void applyChrome() {
        getWindow().setFlags(hideTop ? WindowManager.LayoutParams.FLAG_FULLSCREEN : 0,
                WindowManager.LayoutParams.FLAG_FULLSCREEN);
        topBar.setVisibility(hideTop ? View.GONE : View.VISIBLE);
        int pad = zeroMargin ? 0 : Ui.dp(this, 14);
        tv.setPadding(pad, pad, pad, pad);
        for (int i = 0; i < bottomExtras.length; i++) {
            bottomExtras[i].setVisibility(hideBottom ? View.GONE : View.VISIBLE);
        }
        bottomSpacer.setVisibility(hideBottom ? View.VISIBLE : View.GONE);
    }

    private void openChapterPicker() {
        if (docMode) {
            if (docData == null || docData.chapters.length < 2) return;
            String[] items = new String[docData.chapters.length];
            for (int i = 0; i < items.length; i++) {
                String t = docData.titles[i];
                if (t == null || t.trim().length() == 0) t = "Part " + (i + 1);
                items[i] = t.length() > 70 ? t.substring(0, 70) + "..." : t;
            }
            Ui.dialog(this).setTitle(docTitle).setItems(items, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int which) {
                    chapter = which + 1;
                    targetVerse = 0;
                    targetEnd = 0;
                    highlight = false;
                    render();
                }
            }).setNegativeButton("Cancel", null).show();
            return;
        }
        if (Books.CHAPTERS[book] > 1) {
            Intent i = new Intent(this, ChapterActivity.class);
            i.putExtra("book", book);
            startActivity(i);
        }
    }

    private void goBooks() {
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(i);
    }

    private void showMenu() {
        final java.util.ArrayList<String> items = new java.util.ArrayList<String>();
        final java.util.ArrayList<Integer> codes = new java.util.ArrayList<Integer>();
        items.add("Books");
        codes.add(0);
        if (docMode) {
            items.add("Library...");
            codes.add(1);
            items.add("Parts of this text...");
            codes.add(3);
        } else {
            items.add("Go to reference...");
            codes.add(2);
            items.add("Chapters of " + Books.name(book, lang) + "...");
            codes.add(3);
        }
        items.add(docMode ? "Previous part" : "Previous chapter");
        codes.add(4);
        items.add(docMode ? "Next part" : "Next chapter");
        codes.add(5);
        if (!docMode) {
            items.add("Translation: " + Bible.transName(this, transId) + " (choose)");
            codes.add(6);
        }
        items.add("Text, font and layout...");
        codes.add(7);
        items.add(topText());
        codes.add(8);
        items.add(bottomText());
        codes.add(9);
        items.add(marginText());
        codes.add(10);
        Ui.dialog(this).setTitle(locLabel() + "  -  page " + (page + 1) + " / " + pageStart.length)
                .setItems(items.toArray(new String[items.size()]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        int code = codes.get(which);
                        if (code == 0) goBooks();
                        else if (code == 1) startActivity(new Intent(ReaderActivity.this, LibraryActivity.class));
                        else if (code == 2) Ui.askRef(ReaderActivity.this);
                        else if (code == 3) openChapterPicker();
                        else if (code == 4) goChapter(-1, false);
                        else if (code == 5) goChapter(1, false);
                        else if (code == 6) pickTranslation();
                        else if (code == 7) showSettings();
                        else if (code == 8) {
                            hideTop = !hideTop;
                            applyChrome();
                        } else if (code == 9) {
                            hideBottom = !hideBottom;
                            applyChrome();
                        } else {
                            zeroMargin = !zeroMargin;
                            applyChrome();
                        }
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    // ------------------------------------------------------------------ rendering

    private void render() {
        if (docMode) {
            verses = docVerses();
        } else {
            try {
                verses = Bible.chapter(this, transId, book, chapter);
            } catch (IOException e) {
                verses = new Bible.Verse[0];
            }
        }

        boolean boldOk = Fonts.isSystem(curFontId()); // synthetic bold looks smeared on custom fonts
        SpannableStringBuilder sb = new SpannableStringBuilder();
        entryStart = new int[verses.length];
        targetOffset = -1;
        int hlStart = -1, hlEnd = -1;

        // book title at the very top of chapter 1 (never "Chapter N" titles)
        if (chapter == 1 && headings && verses.length > 0) {
            String bt = docMode ? docTitle : Titles.get(book, lang);
            if (bt != null) {
                int s = sb.length();
                sb.append(bt);
                sb.setSpan(new RelativeSizeSpan(1.2f), s, sb.length(), FLAGS);
                if (boldOk) sb.setSpan(new StyleSpan(Typeface.BOLD), s, sb.length(), FLAGS);
                sb.setSpan(new AlignmentSpan.Standard(Alignment.ALIGN_CENTER), s, sb.length(), FLAGS);
                sb.append("\n\n");
            }
        }
        if (verses.length == 0) sb.append("(This chapter is not available in this translation.)");

        for (int i = 0; i < verses.length; i++) {
            Bible.Verse v = verses[i];
            if (rtl) v.text = fixRtl(v.text);
            entryStart[i] = sb.length();

            if (v.num <= 0 && !headings) continue;

            if (v.num == 0) {
                // section heading: blank line before, larger
                if (sb.length() > 0) {
                    if (sb.charAt(sb.length() - 1) != '\n') sb.append('\n');
                    if (!(sb.length() >= 2 && sb.charAt(sb.length() - 2) == '\n')) sb.append('\n');
                }
                entryStart[i] = sb.length();
                int s = sb.length();
                sb.append(v.text);
                if (boldOk) sb.setSpan(new StyleSpan(Typeface.BOLD), s, sb.length(), FLAGS);
                sb.setSpan(new RelativeSizeSpan(1.12f), s, sb.length(), FLAGS);
                sb.append('\n');
            } else if (v.num < 0) {
                // psalm title / parallel passages: italic, refs inside are tappable
                if (sb.length() > 0 && sb.charAt(sb.length() - 1) != '\n') sb.append('\n');
                entryStart[i] = sb.length();
                int s = sb.length();
                sb.append(v.text);
                sb.setSpan(new StyleSpan(Typeface.ITALIC), s, sb.length(), FLAGS);
                sb.setSpan(new RelativeSizeSpan(0.92f), s, sb.length(), FLAGS);
                List<RefParser.Found> found = RefParser.findAll(v.text);
                for (int k = 0; k < found.size(); k++) {
                    RefParser.Found f = found.get(k);
                    sb.setSpan(new RefSpan(f.ref, null), s + f.start, s + f.end, FLAGS);
                }
                sb.append('\n');
            } else {
                int s = sb.length();
                if (!plain) {
                    String num = String.valueOf(v.num);
                    sb.append(num).append(' ');
                    if (boldOk) sb.setSpan(new StyleSpan(Typeface.BOLD), s, s + num.length(), FLAGS);
                    sb.setSpan(new RelativeSizeSpan(0.75f), s, s + num.length(), FLAGS);
                }

                int ts = sb.length();
                sb.append(v.text);
                for (int k = 0; k < v.links.length; k++) {
                    Bible.Link l = v.links[k];
                    int a = Math.max(0, Math.min(l.start, v.text.length()));
                    int z = Math.max(0, Math.min(l.end, v.text.length()));
                    RefParser.Ref ref = RefParser.parse(l.label);
                    if (ref != null && a < z) sb.setSpan(new RefSpan(ref, null), ts + a, ts + z, FLAGS);
                }
                if (v.noteLabel != null) {
                    RefParser.Ref ref = RefParser.parse(v.noteLabel);
                    if (ref != null) {
                        sb.append(' ');
                        int ns = sb.length();
                        sb.append("[ref]");
                        sb.setSpan(new RefSpan(ref, v.noteText), ns, sb.length(), FLAGS);
                        sb.setSpan(new RelativeSizeSpan(0.8f), ns, sb.length(), FLAGS);
                    }
                }
                // verses run together unless the JSON itself has a line break
                boolean endsWithBreak = sb.length() > 0 && sb.charAt(sb.length() - 1) == '\n';
                if (!endsWithBreak) sb.append((docMode || (!plain && perLine)) ? '\n' : ' ');

                if (highlight && targetVerse > 0 && v.num >= targetVerse && v.num <= targetEnd) {
                    if (hlStart < 0) hlStart = s;
                    hlEnd = sb.length();
                }
                if (targetVerse > 0 && targetOffset < 0 && v.num >= targetVerse) targetOffset = s;
            }
        }
        if (hlStart >= 0 && hlEnd > hlStart) {
            sb.setSpan(new BackgroundColorSpan(0xFFD0D0D0), hlStart, hlEnd, FLAGS);
        }
        applyFallback(sb);

        full = sb;
        anchor = toEnd ? Integer.MAX_VALUE : (targetOffset >= 0 ? targetOffset : 0);
        toEnd = false;
        titleBtn.setText(locLabel());
        transBtn.setText(Bible.transName(this, transId));
        if (tv.getWidth() > 0 && tv.getHeight() > 0) {
            layoutPages();
        } else {
            tv.setText(""); // the layout listener cuts the pages once the screen has a size
            pageLabel.setText("");
        }
    }

    /** Characters the chosen font has no glyph for are drawn with the system serif font instead. */
    private static class FallbackSpan extends MetricAffectingSpan {
        private final Typeface face;

        FallbackSpan(Typeface face) {
            this.face = face;
        }

        @Override
        public void updateDrawState(TextPaint p) {
            p.setTypeface(face);
        }

        @Override
        public void updateMeasureState(TextPaint p) {
            p.setTypeface(face);
        }
    }

    private void applyFallback(SpannableStringBuilder sb) {
        if (coverage == null) return;
        int n = sb.length();
        int run = -1;
        for (int i = 0; i <= n; i++) {
            boolean missing = false;
            if (i < n) {
                char ch = sb.charAt(i);
                missing = ch > ' ' && !coverage.has(ch);
            }
            if (missing) {
                if (run < 0) run = i;
            } else if (run >= 0) {
                sb.setSpan(new FallbackSpan(Typeface.SERIF), run, i, FLAGS);
                run = -1;
            }
        }
    }

    // ------------------------------------------------------------------ pages

    /** Cuts the chapter into pages that each fill the screen exactly (whole lines only). */
    private void layoutPages() {
        int w = tv.getWidth(), h = tv.getHeight();
        if (full == null || w <= 0 || h <= 0) return;
        pagW = w;
        pagH = h;
        pagPadL = tv.getPaddingLeft();
        pagPadT = tv.getPaddingTop();

        // let the TextView itself lay the whole chapter out, so the pages match what it will draw
        applyDirection();
        tv.setText(full);
        tv.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        Layout lay = tv.getLayout();

        ArrayList<int[]> pages = new ArrayList<int[]>();
        if (lay == null || lay.getLineCount() == 0) {
            pages.add(new int[] {0, 0});
        } else {
            int avail = h - tv.getCompoundPaddingTop() - tv.getCompoundPaddingBottom();
            int lines = lay.getLineCount();
            int i = 0;
            while (i < lines) {
                // do not start a page with the blank spacer line that precedes a heading
                while (i < lines - 1 && isBlankLine(lay, i)) i++;
                int top = lay.getLineTop(i);
                int j = i;
                while (j + 1 < lines && lay.getLineBottom(j + 1) - top <= avail) j++;
                pages.add(new int[] {lay.getLineStart(i), lay.getLineEnd(j)});
                i = j + 1;
            }
        }
        pageStart = new int[pages.size()];
        pageEnd = new int[pages.size()];
        for (int k = 0; k < pages.size(); k++) {
            pageStart[k] = pages.get(k)[0];
            pageEnd[k] = pages.get(k)[1];
        }

        page = 0;
        for (int k = 0; k < pageStart.length; k++) {
            if (pageStart[k] <= anchor) page = k;
            else break;
        }
        showPage();
    }

    private boolean isBlankLine(Layout lay, int line) {
        int a = lay.getLineStart(line), b = lay.getLineEnd(line);
        return b - a <= 1 && b > a && full.charAt(a) == '\n';
    }

    private void showPage() {
        if (pageStart.length == 0) return;
        if (page < 0) page = 0;
        if (page >= pageStart.length) page = pageStart.length - 1;
        tv.setText(full.subSequence(pageStart[page], pageEnd[page]));
        pageLabel.setText((page + 1) + " / " + pageStart.length);
    }

    /** dir > 0: forward in reading order, dir < 0: back. Past the last page it continues in the next chapter. */
    private void turn(int dir) {
        if (dir > 0) {
            if (page < pageStart.length - 1) {
                page++;
                showPage();
            } else {
                goChapter(1, false);
            }
        } else {
            if (page > 0) {
                page--;
                showPage();
            } else {
                goChapter(-1, true);
            }
        }
    }

    /** Verse number at the start of the current page (0 if above the first verse). */
    private int topVerse() {
        if (verses.length == 0 || pageStart.length == 0) return Math.max(0, targetVerse);
        int off = pageStart[Math.min(page, pageStart.length - 1)];
        int best = 0;
        for (int i = 0; i < verses.length; i++) {
            if (entryStart[i] > off) break;
            if (verses[i].num > 0) best = verses[i].num;
        }
        return best;
    }

    private void rerenderHere() {
        targetVerse = topVerse();
        targetEnd = targetVerse;
        highlight = false;
        render();
    }

    private void goChapter(int delta, boolean lastPage) {
        if (docMode) {
            int dc = chapter + delta;
            if (docData == null || dc < 1 || dc > docData.chapters.length) return;
            chapter = dc;
            targetVerse = 0;
            targetEnd = 0;
            highlight = false;
            toEnd = lastPage;
            render();
            return;
        }
        int b = book, c = chapter + delta;
        if (c < 1) {
            if (b == 0) return;
            b--;
            c = Books.CHAPTERS[b];
        } else if (c > Books.CHAPTERS[b]) {
            if (b == Books.IDS.length - 1) return;
            b++;
            c = 1;
        }
        book = b;
        chapter = c;
        targetVerse = 0;
        targetEnd = 0;
        highlight = false;
        toEnd = lastPage;
        render();
    }

    /**
     * Horizontal page turns: swipe or tap the left/right edge of the screen. Taps on a cross-reference
     * still open it. Left to right reading: swipe left / tap right = forward.
     */
    private class PageFrame extends FrameLayout {
        private float downX, downY;

        PageFrame(Context c) {
            super(c);
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent ev) {
            int a = ev.getAction();
            if (a == MotionEvent.ACTION_DOWN) {
                downX = ev.getX();
                downY = ev.getY();
                return super.dispatchTouchEvent(ev);
            }
            if (a == MotionEvent.ACTION_UP) {
                float dx = ev.getX() - downX, dy = ev.getY() - downY;
                int slop = Ui.dp(ReaderActivity.this, 12);
                int swipe = Ui.dp(ReaderActivity.this, 48);
                if (Math.abs(dx) >= swipe && Math.abs(dx) > 2 * Math.abs(dy)) {
                    MotionEvent cancel = MotionEvent.obtain(ev);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    super.dispatchTouchEvent(cancel);
                    cancel.recycle();
                    turn(((dx < 0) == ltr()) ? 1 : -1);
                    return true;
                }
                boolean handled = super.dispatchTouchEvent(ev);
                if (Math.abs(dx) <= slop && Math.abs(dy) <= slop && !linkAt(ev.getX(), ev.getY())) {
                    float w = getWidth();
                    if (ev.getX() > w * 0.7f) turn(ltr() ? 1 : -1);
                    else if (ev.getX() < w * 0.3f) turn(ltr() ? -1 : 1);
                }
                return handled;
            }
            return super.dispatchTouchEvent(ev);
        }
    }

    private boolean linkAt(float x, float y) {
        Layout lay = tv.getLayout();
        CharSequence t = tv.getText();
        if (lay == null || lay.getLineCount() == 0 || !(t instanceof Spannable)) return false;
        float px = x - tv.getTotalPaddingLeft(), py = y - tv.getTotalPaddingTop();
        if (px < 0 || py < 0) return false;
        if (py > lay.getLineBottom(lay.getLineCount() - 1)) return false;
        int line = lay.getLineForVertical((int) py);
        if (px > lay.getLineRight(line)) return false;
        int off = lay.getOffsetForHorizontal(line, px);
        return ((Spannable) t).getSpans(off, off, ClickableSpan.class).length > 0;
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_VOLUME_DOWN:
            case KeyEvent.KEYCODE_PAGE_DOWN:
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (event.getRepeatCount() == 0) turn(1);
                return true;
            case KeyEvent.KEYCODE_VOLUME_UP:
            case KeyEvent.KEYCODE_PAGE_UP:
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (event.getRepeatCount() == 0) turn(-1);
                return true;
            default:
                return super.onKeyDown(keyCode, event);
        }
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_VOLUME_DOWN:
            case KeyEvent.KEYCODE_PAGE_DOWN:
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_VOLUME_UP:
            case KeyEvent.KEYCODE_PAGE_UP:
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_LEFT:
                return true;
            default:
                return super.onKeyUp(keyCode, event);
        }
    }

    // ------------------------------------------------------------------ cross references

    private class RefSpan extends ClickableSpan {
        private final RefParser.Ref ref;
        private final String note;

        RefSpan(RefParser.Ref ref, String note) {
            this.ref = ref;
            this.note = note;
        }

        @Override
        public void onClick(View widget) {
            showRef(ref, note);
        }

        @Override
        public void updateDrawState(TextPaint ds) {
            ds.setColor(Color.BLACK);
            ds.setUnderlineText(true);
        }
    }

    private void showRef(final RefParser.Ref r, String note) {
        String body = Bible.rangeText(this, transId, r);
        if (note != null && note.length() > 0) body = note + "\n\n" + body;
        Ui.dialog(this).setTitle(RefParser.label(r)).setMessage(body)
                .setPositiveButton("Go", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        Ui.openRef(ReaderActivity.this, r, true);
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    // ------------------------------------------------------------------ translation

    private void pickTranslation() {
        final List<Bible.Trans> list = Bible.translations(this);
        String[] items = new String[list.size()];
        for (int i = 0; i < items.length; i++) {
            Bible.Trans t = list.get(i);
            items[i] = (t.id.equals(transId) ? "* " : "   ") + t.name + "  (" + t.lang + ")";
        }
        Ui.dialog(this).setTitle("Translation")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        int keep = topVerse();
                        Bible.Trans t = list.get(which);
                        transId = t.id;
                        rtl = t.rtl;
                        lang = t.lang;
                        updateFace();
                        targetVerse = keep;
                        targetEnd = keep;
                        highlight = false;
                        render();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ------------------------------------------------------------------ fonts / direction

    /** Chapter heading (when the file gives one) + paragraphs of the current library chapter. */
    private Bible.Verse[] docVerses() {
        if (docData == null || chapter < 1 || chapter > docData.chapters.length) return new Bible.Verse[0];
        Bible.Verse[] body = docData.chapters[chapter - 1];
        String t = docData.titles[chapter - 1];
        int extra = (t != null && t.trim().length() > 0) ? 1 : 0;
        Bible.Verse[] out = new Bible.Verse[body.length + extra];
        if (extra == 1) {
            Bible.Verse h = new Bible.Verse();
            h.num = 0;
            h.text = t.trim();
            out[0] = h;
        }
        System.arraycopy(body, 0, out, extra, body.length);
        return out;
    }

    /** Name of what is open: book + chapter (in the translation's language) or the library text. */
    private String locLabel() {
        if (docMode) {
            return (docData != null && docData.chapters.length > 1) ? docTitle + " " + chapter : docTitle;
        }
        return Books.name(book, lang) + " " + chapter;
    }

    private String curFontId() {
        return (rtl && fontRtl != null) ? fontRtl : fontId;
    }

    private void updateFace() {
        String id = curFontId();
        face = Fonts.load(this, id);
        coverage = Fonts.coverage(this, id);
    }

    /** B Nazanin is drawn small for its point size, so Persian/Arabic gets a little more size. */
    private float effSize() {
        return (rtl && curFontId().toLowerCase().contains("nazanin")) ? textSize * 1.25f : textSize;
    }

    private void applyDirection() {
        tv.setTypeface(face);
        tv.setTextSize(effSize());
        tv.setLineSpacing(Ui.dp(this, rtl ? 6 : 3), 1.0f);
        if (Build.VERSION.SDK_INT >= 17) {
            tv.setTextDirection(rtl ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LTR);
        }
    }

    /** Glyphs B Nazanin lacks: alef wasla -> alef, Arabic separators -> plain ones, hamza marks composed. */
    private static String fixRtl(String s) {
        s = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFC);
        return s.replace('\u0671', '\u0627').replace('\u066C', ',').replace('\u066B', '.');
    }

    private String fontLabel() {
        return "Font" + (rtl ? " (Persian/Arabic)" : "") + ": " + Fonts.nameOf(this, curFontId());
    }

    // ------------------------------------------------------------------ settings + fonts

    private void changeSize(float delta) {
        float s = textSize + delta;
        if (s < 10f) s = 10f;
        if (s > 48f) s = 48f;
        textSize = s;
        rerenderHere();
    }

    private String plainText() {
        return "Plain text: " + (plain ? "ON" : "OFF") + "\n(no verse numbers, verses run together)";
    }

    private String layoutText() {
        return "Verses: " + (perLine ? "one per line" : "flowing") + (plain ? "  (not used in plain text)" : "");
    }

    private String headingsText() {
        return "Headings and titles: " + (headings ? "ON" : "OFF");
    }

    private String topText() {
        return "Top bar and status bar: " + (hideTop ? "HIDDEN (show)" : "shown (hide)");
    }

    private String bottomText() {
        return "Bottom buttons: " + (hideBottom ? "Menu only (show all)" : "all (Menu only)");
    }

    private String marginText() {
        return "Margins: " + (zeroMargin ? "ZERO (restore)" : "normal (zero on all sides)");
    }

    private void showSettings() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 10);
        box.setPadding(p, p, p, p);
        scroll.addView(box);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        final TextView sizeLabel = Ui.label(this, (int) textSize + " sp", 18);
        sizeLabel.setGravity(Gravity.CENTER);
        row.addView(Ui.button(this, "A -", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                changeSize(-1f);
                sizeLabel.setText((int) textSize + " sp");
            }
        }), Ui.weight(this, 1));
        row.addView(sizeLabel, Ui.weight(this, 1));
        row.addView(Ui.button(this, "A +", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                changeSize(1f);
                sizeLabel.setText((int) textSize + " sp");
            }
        }), Ui.weight(this, 1));
        box.addView(row, Ui.full(this));

        settingsFontBtn = Ui.button(this, fontLabel(), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showFonts();
            }
        });
        box.addView(settingsFontBtn, Ui.full(this));

        box.addView(Ui.button(this, plainText(), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                plain = !plain;
                ((TextView) v).setText(plainText());
                rerenderHere();
            }
        }), Ui.full(this));

        box.addView(Ui.button(this, layoutText(), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                perLine = !perLine;
                ((TextView) v).setText(layoutText());
                rerenderHere();
            }
        }), Ui.full(this));

        box.addView(Ui.button(this, headingsText(), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                headings = !headings;
                ((TextView) v).setText(headingsText());
                rerenderHere();
            }
        }), Ui.full(this));

        box.addView(Ui.button(this, topText(), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                hideTop = !hideTop;
                ((TextView) v).setText(topText());
                applyChrome();
            }
        }), Ui.full(this));

        box.addView(Ui.button(this, bottomText(), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                hideBottom = !hideBottom;
                ((TextView) v).setText(bottomText());
                applyChrome();
            }
        }), Ui.full(this));

        box.addView(Ui.button(this, marginText(), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                zeroMargin = !zeroMargin;
                ((TextView) v).setText(marginText());
                applyChrome();
            }
        }), Ui.full(this));

        Ui.dialog(this).setTitle("Text and layout").setView(scroll)
                .setPositiveButton("Done", null)
                .show();
    }

    private void setFont(String id) {
        if (rtl) fontRtl = id;
        else fontId = id;
        updateFace();
        sp.edit().putString(rtl ? "fontrtl" : "font", id).commit();
        if (settingsFontBtn != null) settingsFontBtn.setText(fontLabel());
        rerenderHere();
    }

    private void showFonts() {
        final List<Fonts.Entry> list = Fonts.list(this);
        final int n = list.size();
        String[] items = new String[n + 2];
        for (int i = 0; i < n; i++) {
            items[i] = (list.get(i).id.equals(curFontId()) ? "* " : "   ") + list.get(i).name;
        }
        items[n] = "Import font from storage...";
        items[n + 1] = "Import font using another app...";
        Ui.dialog(this).setTitle("Font")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        if (which < n) setFont(list.get(which).id);
                        else if (which == n) importFromStorage();
                        else importViaApp();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void importFromStorage() {
        File start = new File(Environment.getExternalStorageDirectory(), "Download");
        if (!start.isDirectory()) start = Environment.getExternalStorageDirectory();
        FilePicker.show(this, start, new FilePicker.Listener() {
            @Override
            public void onFile(File f) {
                try {
                    InputStream in = new FileInputStream(f);
                    setFont(Fonts.importStream(ReaderActivity.this, in, f.getName()));
                    Toast.makeText(ReaderActivity.this, "Font imported", Toast.LENGTH_SHORT).show();
                } catch (IOException e) {
                    Toast.makeText(ReaderActivity.this, "Could not import: " + e.getMessage(),
                            Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    private void importViaApp() {
        try {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("*/*");
            i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(Intent.createChooser(i, "Choose a .ttf or .otf font"), REQ_FONT);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "No file app found. Use 'from storage' instead.", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_FONT || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        try {
            InputStream in = getContentResolver().openInputStream(uri);
            if (in == null) throw new IOException("Cannot open file");
            setFont(Fonts.importStream(this, in, uri.getLastPathSegment()));
            Toast.makeText(this, "Font imported", Toast.LENGTH_SHORT).show();
        } catch (IOException e) {
            Toast.makeText(this, "Could not import: " + e.getMessage(), Toast.LENGTH_LONG).show();
        } catch (RuntimeException e) {
            Toast.makeText(this, "Could not import that file", Toast.LENGTH_LONG).show();
        }
    }
}

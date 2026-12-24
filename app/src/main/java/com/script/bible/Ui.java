package com.script.bible;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Tiny view helpers. High contrast, flat, no animation: made for e-ink. */
final class Ui {
    private Ui() {}

    static int dp(Context c, float v) {
        return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f);
    }

    /** Black-outlined button that inverts (black fill, white text) while pressed. */
    static TextView button(Context c, String text, View.OnClickListener l) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(15);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(dp(c, 6), dp(c, 12), dp(c, 6), dp(c, 12));

        GradientDrawable normal = new GradientDrawable();
        normal.setColor(Color.WHITE);
        normal.setStroke(dp(c, 2), Color.BLACK);
        GradientDrawable pressed = new GradientDrawable();
        pressed.setColor(Color.BLACK);
        pressed.setStroke(dp(c, 2), Color.BLACK);
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[] {android.R.attr.state_pressed}, pressed);
        states.addState(new int[] {}, normal);
        t.setBackgroundDrawable(states);

        t.setTextColor(new ColorStateList(
                new int[][] {{android.R.attr.state_pressed}, {}},
                new int[] {Color.WHITE, Color.BLACK}));
        t.setClickable(true);
        t.setOnClickListener(l);
        return t;
    }

    /** Layout params for a child of a horizontal LinearLayout, with a small gap. */
    static LinearLayout.LayoutParams weight(Context c, float w) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, w);
        int m = dp(c, 2);
        p.setMargins(m, m, m, m);
        return p;
    }

    static LinearLayout.LayoutParams full(Context c) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        int m = dp(c, 2);
        p.setMargins(m, m, m, m);
        return p;
    }

    static TextView label(Context c, String text, float sp) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(sp);
        t.setTextColor(Color.BLACK);
        t.setTypeface(Typeface.SERIF, Typeface.BOLD);
        return t;
    }

    interface Pick {
        void pick(int index);
    }

    /** Grid of buttons, "cols" per row. */
    static View grid(Context c, String[] labels, int cols, final Pick pick) {
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < labels.length; i += cols) {
            LinearLayout row = new LinearLayout(c);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int j = 0; j < cols; j++) {
                int idx = i + j;
                if (idx < labels.length) {
                    final int k = idx;
                    row.addView(button(c, labels[idx], new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            pick.pick(k);
                        }
                    }), weight(c, 1));
                } else {
                    row.addView(new View(c), weight(c, 1));
                }
            }
            col.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        return col;
    }

    /**
     * Dialog builder with plain black title and message. The stock Holo title is light blue and
     * its text can vanish on e-ink, so title and message are drawn by our own views.
     */
    static AlertDialog.Builder dialog(final Context c) {
        return new AlertDialog.Builder(c, AlertDialog.THEME_HOLO_LIGHT) {
            @Override
            public AlertDialog.Builder setTitle(CharSequence title) {
                LinearLayout box = new LinearLayout(c);
                box.setOrientation(LinearLayout.VERTICAL);
                TextView t = new TextView(c);
                t.setText(title);
                t.setTextColor(Color.BLACK);
                t.setTextSize(18);
                t.setTypeface(Typeface.SERIF, Typeface.BOLD);
                t.setPadding(dp(c, 16), dp(c, 12), dp(c, 16), dp(c, 10));
                box.addView(t);
                View line = new View(c);
                line.setBackgroundColor(Color.BLACK);
                box.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 2)));
                return setCustomTitle(box);
            }

            @Override
            public AlertDialog.Builder setMessage(CharSequence message) {
                android.widget.ScrollView sv = new android.widget.ScrollView(c);
                TextView t = new TextView(c);
                t.setText(message);
                t.setTextColor(Color.BLACK);
                t.setTextSize(18);
                t.setTypeface(Typeface.SERIF);
                t.setLineSpacing(dp(c, 3), 1.0f);
                t.setPadding(dp(c, 16), dp(c, 12), dp(c, 16), dp(c, 12));
                sv.addView(t);
                return setView(sv);
            }
        };
    }

    /** Opens the reader at a reference. A new screen is pushed, so Back returns to where you were. */
    static void openRef(Context c, RefParser.Ref r, boolean highlight) {
        Intent i = new Intent(c, ReaderActivity.class);
        i.putExtra("book", r.book);
        i.putExtra("chapter", r.chapter);
        i.putExtra("verse", r.verse);
        i.putExtra("verseEnd", r.verseEnd);
        i.putExtra("hl", highlight && r.verse > 0);
        c.startActivity(i);
    }

    /** "Go to" box: type John 3:16, 1 cor 13, ps 23 ... */
    static void askRef(final Activity a) {
        final EditText et = new EditText(a);
        et.setSingleLine(true);
        et.setHint("e.g. John 3:16");
        et.setTextColor(Color.BLACK);
        et.setInputType(InputType.TYPE_CLASS_TEXT);
        dialog(a).setTitle("Go to").setView(et)
                .setPositiveButton("Go", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        String s = et.getText().toString();
                        RefParser.Ref r = RefParser.parse(s);
                        if (r == null) {
                            Toast.makeText(a, "Not found: " + s, Toast.LENGTH_SHORT).show();
                        } else {
                            openRef(a, r, true);
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}

package com.td.tappytv;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.Animatable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.TypefaceSpan;
import android.util.AttributeSet;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A speech box from an old video game: Tappy's words type out while his mouth moves. */
public final class Speech extends TextView {
    private static final int LETTER = 24, BREATH = 260;     // milliseconds after a letter, and after a sentence
    static final Pattern LINK = Pattern.compile("https?://|[\\w-]+(\\.[\\w-]+)+/[\\w./-]*\\w");
    private final Paint paint = new Paint();
    private final int line, border, fill;
    private ImageView cat;
    private String words = "";
    private int said;
    private final Runnable next = this::type;

    public Speech(Context context, AttributeSet attributes) {
        super(context, attributes);
        line = Math.round(2 * getResources().getDisplayMetrics().density);
        border = context.getColor(R.color.text);
        fill = context.getColor(R.color.surface);
    }

    void from(ImageView speaker) { cat = speaker; }

    /** The same words again change nothing, so a refresh of the page does not make him start over. */
    void say(String text) {
        if (text.equals(words)) return;
        words = text;
        again();
    }

    void again() {
        removeCallbacks(next);
        said = ValueAnimator.areAnimatorsEnabled() ? 0 : words.length();
        show();
        if (said < words.length()) postDelayed(next, BREATH); else rest();
    }

    void hush() {
        removeCallbacks(next);
        said = words.length();
        show();
        rest();
    }

    private void type() {
        said++;
        show();
        if (said >= words.length()) { rest(); return; }
        char c = words.charAt(said - 1);
        boolean stop = ".!?".indexOf(c) >= 0 && Character.isWhitespace(words.charAt(said));
        if (cat != null) cat.setImageResource(stop || said / 4 % 2 == 1 ? R.drawable.tappy_normal : R.drawable.tappy_talk);
        postDelayed(next, stop ? BREATH : LETTER);
    }

    /** Web addresses are in the plain font, which is easier to copy from a TV. Words still to come are already there but invisible, so lines never jump. */
    private void show() {
        SpannableString text = new SpannableString(words);
        Matcher link = LINK.matcher(words);
        while (link.find()) text.setSpan(new TypefaceSpan("sans-serif"), link.start(), link.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (said < words.length()) text.setSpan(new ForegroundColorSpan(Color.TRANSPARENT), said, words.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        setText(text);
    }

    private void rest() {
        if (cat == null) return;
        cat.setImageResource(R.drawable.tappy_waiting);
        if (ValueAnimator.areAnimatorsEnabled() && cat.getDrawable() instanceof Animatable) ((Animatable) cat.getDrawable()).start();
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(next);
        super.onDetachedFromWindow();
    }

    /** Square steps for corners, and a point at the top toward the cat. */
    @Override protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight(), top = 4 * line, x = 14 * line;
        box(canvas, border, 0, top, w, h);
        box(canvas, fill, line, top + line, w - line, h - line);
        for (int i = 0; i < 4; i++) {
            rect(canvas, border, x - i * line, i * line, x + (i + 2) * line, (i + 1) * line);
            if (i > 0) rect(canvas, fill, x - (i - 1) * line, i * line, x + (i + 1) * line, (i + 1) * line);
        }
        rect(canvas, fill, x - 3 * line, top, x + 5 * line, top + line);
        super.onDraw(canvas);
    }

    private void box(Canvas canvas, int colour, int left, int top, int right, int bottom) {
        rect(canvas, colour, left + 2 * line, top, right - 2 * line, bottom);
        rect(canvas, colour, left + line, top + line, right - line, bottom - line);
        rect(canvas, colour, left, top + 2 * line, right, bottom - 2 * line);
    }

    private void rect(Canvas canvas, int colour, int left, int top, int right, int bottom) {
        paint.setColor(colour);
        canvas.drawRect(left, top, right, bottom, paint);
    }
}

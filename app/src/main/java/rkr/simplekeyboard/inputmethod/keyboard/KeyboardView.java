/*
 * Copyright (C) 2010 The Android Open Source Project
 * Copyright (C) 2025 Raimondas Rimkus
 * Copyright (C) 2021 wittmane
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package rkr.simplekeyboard.inputmethod.keyboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Paint.Align;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.View;

import java.util.HashSet;

import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.compat.PreferenceManagerCompat;
import rkr.simplekeyboard.inputmethod.keyboard.internal.KeyDrawParams;
import rkr.simplekeyboard.inputmethod.keyboard.internal.KeyVisualAttributes;
import rkr.simplekeyboard.inputmethod.latin.common.Constants;
import rkr.simplekeyboard.inputmethod.latin.settings.Settings;
import rkr.simplekeyboard.inputmethod.latin.utils.TypefaceUtils;

/**
 * A view that renders a virtual {@link Keyboard}.
 *
 * @attr ref R.styleable#KeyboardView_keyBackground
 * @attr ref R.styleable#KeyboardView_functionalKeyBackground
 * @attr ref R.styleable#KeyboardView_spacebarBackground
 * @attr ref R.styleable#KeyboardView_spacebarIconWidthRatio
 * @attr ref R.styleable#Keyboard_Key_keyLabelFlags
 * @attr ref R.styleable#KeyboardView_keyHintLetterPadding
 * @attr ref R.styleable#KeyboardView_keyShiftedLetterHintPadding
 * @attr ref R.styleable#KeyboardView_keyTextShadowRadius
 * @attr ref R.styleable#KeyboardView_verticalCorrection
 * @attr ref R.styleable#Keyboard_Key_keyTypeface
 * @attr ref R.styleable#Keyboard_Key_keyLetterSize
 * @attr ref R.styleable#Keyboard_Key_keyLabelSize
 * @attr ref R.styleable#Keyboard_Key_keyLargeLetterRatio
 * @attr ref R.styleable#Keyboard_Key_keyLargeLabelRatio
 * @attr ref R.styleable#Keyboard_Key_keyHintLetterRatio
 * @attr ref R.styleable#Keyboard_Key_keyShiftedLetterHintRatio
 * @attr ref R.styleable#Keyboard_Key_keyHintLabelRatio
 * @attr ref R.styleable#Keyboard_Key_keyLabelOffCenterRatio
 * @attr ref R.styleable#Keyboard_Key_keyHintLabelOffCenterRatio
 * @attr ref R.styleable#Keyboard_Key_keyPreviewTextRatio
 * @attr ref R.styleable#Keyboard_Key_keyTextColor
 * @attr ref R.styleable#Keyboard_Key_keyTextColorDisabled
 * @attr ref R.styleable#Keyboard_Key_keyTextShadowColor
 * @attr ref R.styleable#Keyboard_Key_keyHintLetterColor
 * @attr ref R.styleable#Keyboard_Key_keyHintLabelColor
 * @attr ref R.styleable#Keyboard_Key_keyShiftedLetterHintInactivatedColor
 * @attr ref R.styleable#Keyboard_Key_keyShiftedLetterHintActivatedColor
 * @attr ref R.styleable#Keyboard_Key_keyPreviewTextColor
 */
public class KeyboardView extends View {
    // XML attributes
    private final KeyVisualAttributes mKeyVisualAttributes;
    // Default keyLabelFlags from {@link KeyboardTheme}.
    // Currently only "alignHintLabelToBottom" is supported.
    private final int mDefaultKeyLabelFlags;
    private final float mKeyHintLetterPadding;
    private final float mKeyShiftedLetterHintPadding;
    private final float mKeyTextShadowRadius;
    private final float mVerticalCorrection;
    private final Drawable mKeyBackground;
    private final Drawable mFunctionalKeyBackground;
    private final Drawable mSpacebarBackground;
    private final Rect mKeyBackgroundPadding = new Rect();
    private static final float KET_TEXT_SHADOW_RADIUS_DISABLED = -1.0f;
    protected int mCustomColor = 0;
    protected KeyboardTheme mTheme;

    // The maximum key label width in the proportion to the key width.
    private static final float MAX_LABEL_RATIO = 0.90f;
    private static final int MAX_HINT_FIT_ATTEMPTS = 8;
    private static final float BOUNDS_EPSILON = 0.01f;

    // Main keyboard
    // TODO: Consider having a dummy keyboard object to make this @NonNull
    private Keyboard mKeyboard;
    private final KeyDrawParams mKeyDrawParams = new KeyDrawParams();

    // Drawing
    /** True if all keys should be drawn */
    private boolean mInvalidateAllKeys;
    /** The keys that should be drawn */
    private final HashSet<Key> mInvalidatedKeys = new HashSet<>();
    /** The working rectangle for clipping */
    private final Rect mClipRect = new Rect();
    /** The keyboard bitmap buffer for faster updates */
    private Bitmap mOffscreenBuffer;
    /** The canvas for the above mutable keyboard bitmap */
    private final Canvas mOffscreenCanvas = new Canvas();
    private final Paint mPaint = new Paint();
    private final Paint.FontMetrics mFontMetrics = new Paint.FontMetrics();
    private final Rect mTextBounds = new Rect();
    private final RectF mPrimaryLabelBounds = new RectF();
    private final RectF mHintLabelBounds = new RectF();

    public KeyboardView(final Context context, final AttributeSet attrs) {
        this(context, attrs, R.attr.keyboardViewStyle);
    }

    public KeyboardView(final Context context, final AttributeSet attrs, final int defStyle) {
        super(context, attrs, defStyle);

        final TypedArray keyboardViewAttr = context.obtainStyledAttributes(attrs,
                R.styleable.KeyboardView, defStyle, R.style.KeyboardView);
        mKeyBackground = keyboardViewAttr.getDrawable(R.styleable.KeyboardView_keyBackground);
        mKeyBackground.getPadding(mKeyBackgroundPadding);
        final Drawable functionalKeyBackground = keyboardViewAttr.getDrawable(
                R.styleable.KeyboardView_functionalKeyBackground);
        mFunctionalKeyBackground = (functionalKeyBackground != null) ? functionalKeyBackground
                : mKeyBackground;
        final Drawable spacebarBackground = keyboardViewAttr.getDrawable(
                R.styleable.KeyboardView_spacebarBackground);
        mSpacebarBackground = (spacebarBackground != null) ? spacebarBackground : mKeyBackground;
        mKeyHintLetterPadding = keyboardViewAttr.getDimension(
                R.styleable.KeyboardView_keyHintLetterPadding, 0.0f);
        mKeyShiftedLetterHintPadding = keyboardViewAttr.getDimension(
                R.styleable.KeyboardView_keyShiftedLetterHintPadding, 0.0f);
        mKeyTextShadowRadius = keyboardViewAttr.getFloat(
                R.styleable.KeyboardView_keyTextShadowRadius, KET_TEXT_SHADOW_RADIUS_DISABLED);
        mVerticalCorrection = keyboardViewAttr.getDimension(
                R.styleable.KeyboardView_verticalCorrection, 0.0f);
        keyboardViewAttr.recycle();

        final TypedArray keyAttr = context.obtainStyledAttributes(attrs,
                R.styleable.Keyboard_Key, defStyle, R.style.KeyboardView);
        mDefaultKeyLabelFlags = keyAttr.getInt(R.styleable.Keyboard_Key_keyLabelFlags, 0);
        mKeyVisualAttributes = KeyVisualAttributes.newInstance(keyAttr);
        keyAttr.recycle();

        mPaint.setAntiAlias(true);
    }

    private static void blendAlpha(final Paint paint, final int alpha) {
        final int color = paint.getColor();
        paint.setARGB((paint.getAlpha() * alpha) / Constants.Color.ALPHA_OPAQUE,
                Color.red(color), Color.green(color), Color.blue(color));
    }

    /**
     * Attaches a keyboard to this view. The keyboard can be switched at any time and the
     * view will re-layout itself to accommodate the keyboard.
     * @see Keyboard
     * @see #getKeyboard()
     * @param keyboard the keyboard to display in this view
     */
    public void setKeyboard(final Keyboard keyboard) {
        mKeyboard = keyboard;
        updateKeyDrawParams(keyboard);
        final SharedPreferences prefs = PreferenceManagerCompat.getDeviceSharedPreferences(getContext());
        mCustomColor = Settings.readKeyboardColor(prefs, getContext());
        mTheme = Settings.getKeyboardTheme(getContext());
        invalidateAllKeys();
        requestLayout();
    }

    protected void updateKeyDrawParams(final Keyboard keyboard) {
        if (keyboard == null) {
            return;
        }
        final int keyHeight = keyboard.mMostCommonKeyHeight;
        final Resources res = getResources();
        mKeyDrawParams.updateParams(keyHeight, mKeyVisualAttributes, res);
        mKeyDrawParams.updateParams(keyHeight, keyboard.mKeyVisualAttributes, res);
    }

    public void onConfigurationChanged() {
        updateKeyDrawParams(mKeyboard);
        invalidateAllKeys();
    }

    @Override
    protected void onConfigurationChanged(final Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        onConfigurationChanged();
    }

    /**
     * Returns the current keyboard being displayed by this view.
     * @return the currently attached keyboard
     * @see #setKeyboard(Keyboard)
     */
    public Keyboard getKeyboard() {
        return mKeyboard;
    }

    protected float getVerticalCorrection() {
        return mVerticalCorrection;
    }

    protected KeyDrawParams getKeyDrawParams() {
        return mKeyDrawParams;
    }

    @Override
    protected void onMeasure(final int widthMeasureSpec, final int heightMeasureSpec) {
        final Keyboard keyboard = getKeyboard();
        if (keyboard == null) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            return;
        }
        // The main keyboard expands to the entire this {@link KeyboardView}.
        final int width = keyboard.mOccupiedWidth + getPaddingLeft() + getPaddingRight();
        final int height = keyboard.mOccupiedHeight + getPaddingTop() + getPaddingBottom();
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onDraw(final Canvas canvas) {
        super.onDraw(canvas);
        if (canvas.isHardwareAccelerated()) {
            onDrawKeyboard(canvas);
            return;
        }

        final boolean bufferNeedsUpdates = mInvalidateAllKeys || !mInvalidatedKeys.isEmpty();
        if (bufferNeedsUpdates || mOffscreenBuffer == null) {
            if (maybeAllocateOffscreenBuffer()) {
                mInvalidateAllKeys = true;
                // TODO: Stop using the offscreen canvas even when in software rendering
                mOffscreenCanvas.setBitmap(mOffscreenBuffer);
            }
            onDrawKeyboard(mOffscreenCanvas);
        }
        canvas.drawBitmap(mOffscreenBuffer, 0.0f, 0.0f, null);
    }

    private boolean maybeAllocateOffscreenBuffer() {
        final int width = getWidth();
        final int height = getHeight();
        if (width == 0 || height == 0) {
            return false;
        }
        if (mOffscreenBuffer != null && mOffscreenBuffer.getWidth() == width
                && mOffscreenBuffer.getHeight() == height) {
            return false;
        }
        freeOffscreenBuffer();
        mOffscreenBuffer = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        return true;
    }

    private void freeOffscreenBuffer() {
        mOffscreenCanvas.setBitmap(null);
        mOffscreenCanvas.setMatrix(null);
        if (mOffscreenBuffer != null) {
            mOffscreenBuffer.recycle();
            mOffscreenBuffer = null;
        }
    }

    private void onDrawKeyboard(final Canvas canvas) {
        final Keyboard keyboard = getKeyboard();
        if (keyboard == null) {
            return;
        }

        final Paint paint = mPaint;
        final Drawable background = getBackground();
        if (background != null && mTheme.mCustomColorSupport) {
            if (keyboard.getClass() == MoreKeysKeyboard.class) {
                background.setColorFilter(mCustomColor, PorterDuff.Mode.OVERLAY);
            } else {
                setBackgroundColor(mCustomColor);
            }
        }
        // Calculate clip region and set.
        final boolean drawAllKeys = mInvalidateAllKeys || mInvalidatedKeys.isEmpty();
        final boolean isHardwareAccelerated = canvas.isHardwareAccelerated();
        // TODO: Confirm if it's really required to draw all keys when hardware acceleration is on.
        if (drawAllKeys || isHardwareAccelerated) {
            if (!isHardwareAccelerated && background != null) {
                // Need to draw keyboard background on {@link #mOffscreenBuffer}.
                canvas.drawColor(Color.BLACK, PorterDuff.Mode.CLEAR);
                background.draw(canvas);
            }
            // Draw all keys.
            for (final Key key : keyboard.getSortedKeys()) {
                onDrawKey(key, canvas, paint);
            }
        } else {
            for (final Key key : mInvalidatedKeys) {
                if (!keyboard.hasKey(key)) {
                    continue;
                }
                if (background != null) {
                    // Need to redraw key's background on {@link #mOffscreenBuffer}.
                    final int x = key.getX() + getPaddingLeft();
                    final int y = key.getY() + getPaddingTop();
                    mClipRect.set(x, y, x + key.getWidth(), y + key.getHeight());
                    canvas.save();
                    canvas.clipRect(mClipRect);
                    canvas.drawColor(Color.BLACK, PorterDuff.Mode.CLEAR);
                    background.draw(canvas);
                    canvas.restore();
                }
                onDrawKey(key, canvas, paint);
            }
        }

        mInvalidatedKeys.clear();
        mInvalidateAllKeys = false;
    }

    private void onDrawKey(final Key key, final Canvas canvas,
            final Paint paint) {
        final int keyDrawX = key.getX() + getPaddingLeft();
        final int keyDrawY = key.getY() + getPaddingTop();
        canvas.translate(keyDrawX, keyDrawY);

        final KeyVisualAttributes attr = key.getVisualAttributes();
        final KeyDrawParams params = mKeyDrawParams.mayCloneAndUpdateParams(
                key.getHeight(), attr, getResources());
        params.mAnimAlpha = Constants.Color.ALPHA_OPAQUE;

        if (!key.isSpacer()) {
            final Drawable background = key.selectBackgroundDrawable(
                    mKeyBackground, mFunctionalKeyBackground, mSpacebarBackground);
            if (background != null) {
                onDrawKeyBackground(key, canvas, background);
            }
        }
        onDrawKeyTopVisuals(key, canvas, paint, params);

        canvas.translate(-keyDrawX, -keyDrawY);
    }

    // Draw key background.
    protected void onDrawKeyBackground(final Key key, final Canvas canvas,
            final Drawable background) {
        final int keyWidth = key.getWidth();
        final int keyHeight = key.getHeight();
        final Rect padding = mKeyBackgroundPadding;
        final int bgWidth = keyWidth + padding.left + padding.right;
        final int bgHeight = keyHeight + padding.top + padding.bottom;
        final int bgX = -padding.left;
        final int bgY = -padding.top;
        final Rect bounds = background.getBounds();
        if (bgWidth != bounds.right || bgHeight != bounds.bottom) {
            background.setBounds(0, 0, bgWidth, bgHeight);
        }
        canvas.translate(bgX, bgY);
        background.draw(canvas);
        canvas.translate(-bgX, -bgY);
    }

    // Draw key top visuals.
    protected void onDrawKeyTopVisuals(final Key key, final Canvas canvas,
            final Paint paint, final KeyDrawParams params) {
        final int keyWidth = key.getWidth();
        final int keyHeight = key.getHeight();
        final float centerX = keyWidth * 0.5f;
        final float centerY = keyHeight * 0.5f;

        // Draw key label.
        final Keyboard keyboard = getKeyboard();
        final Drawable icon = (keyboard == null) ? null
                : key.getIcon(keyboard.mIconsSet, params.mAnimAlpha);
        float labelX = centerX;
        float labelBaseline = centerY;
        boolean hasPrimaryBounds = false;
        final String label = key.getLabel();
        if (label != null) {
            paint.setTypeface(key.selectTypeface(params));
            paint.setTextSize(key.selectTextSize(params));
            final float maxLabelWidth = keyWidth * MAX_LABEL_RATIO;
            final boolean autoXScaleOnly = key.needsAutoXScale() && !key.needsAutoScale();
            final float initialLabelWidth = TypefaceUtils.getStringWidth(label, paint);
            if (!autoXScaleOnly && maxLabelWidth > 0.0f && initialLabelWidth > maxLabelWidth) {
                paint.setTextSize(paint.getTextSize() * (maxLabelWidth / initialLabelWidth));
            }
            float labelCharHeight = TypefaceUtils.getReferenceCharHeight(paint);

            // Vertical label text alignment.
            labelBaseline = centerY + labelCharHeight / 2.0f;
            paint.getTextBounds(label, 0, label.length(), mTextBounds);
            final float labelTop = labelBaseline + mTextBounds.top;
            final float labelBottom = labelBaseline + mTextBounds.bottom;
            if (keyHeight > 0 && (labelTop < 0.0f || labelBottom > keyHeight)) {
                float vScale = 1.0f;
                if (labelTop < 0.0f && centerY > labelTop) {
                    vScale = Math.min(vScale, centerY / (centerY - labelTop));
                }
                if (labelBottom > keyHeight && labelBottom > centerY) {
                    vScale = Math.min(vScale, (keyHeight - centerY) / (labelBottom - centerY));
                }
                if (vScale < 1.0f && vScale > 0.0f) {
                    paint.setTextSize(paint.getTextSize() * vScale);
                    labelCharHeight = TypefaceUtils.getReferenceCharHeight(paint);
                    labelBaseline = centerY + labelCharHeight / 2.0f;
                }
            }

            final float labelCharWidth = TypefaceUtils.getReferenceCharWidth(paint);

            // Horizontal label text alignment.
            if (key.isAlignLabelOffCenter()) {
                // The label is placed off center of the key. Used mainly on "phone number" layout.
                final float minLabelX = (keyWidth - maxLabelWidth) * 0.5f;
                labelX = Math.max(minLabelX,
                        centerX + params.mLabelOffCenterRatio * labelCharWidth);
                paint.setTextAlign(Align.LEFT);
            } else {
                labelX = centerX;
                paint.setTextAlign(Align.CENTER);
            }
            if (autoXScaleOnly && maxLabelWidth > 0.0f) {
                final float labelWidth = TypefaceUtils.getStringWidth(label, paint);
                if (labelWidth > maxLabelWidth) {
                    paint.setTextScaleX(maxLabelWidth / labelWidth);
                }
            }

            computeRenderedTextBounds(label, labelX, labelBaseline, paint, mPrimaryLabelBounds);
            hasPrimaryBounds = !mPrimaryLabelBounds.isEmpty();
            if (hasPrimaryBounds && keyWidth > 0) {
                if (mPrimaryLabelBounds.right > keyWidth) {
                    final float dx = Math.max(keyWidth - mPrimaryLabelBounds.right,
                            -mPrimaryLabelBounds.left);
                    labelX += dx;
                    mPrimaryLabelBounds.offset(dx, 0.0f);
                }
                if (mPrimaryLabelBounds.left < 0.0f) {
                    final float dx = Math.min(-mPrimaryLabelBounds.left,
                            keyWidth - mPrimaryLabelBounds.right);
                    labelX += dx;
                    mPrimaryLabelBounds.offset(dx, 0.0f);
                }
            }

            paint.setColor(key.selectTextColor(params));
            // Set a drop shadow for the text if the shadow radius is positive value.
            if (mKeyTextShadowRadius > 0.0f) {
                paint.setShadowLayer(mKeyTextShadowRadius, 0.0f, 0.0f, params.mTextShadowColor);
            } else {
                paint.clearShadowLayer();
            }

            blendAlpha(paint, params.mAnimAlpha);
            canvas.drawText(label, 0, label.length(), labelX, labelBaseline, paint);
            // Turn off drop shadow and reset x-scale.
            paint.clearShadowLayer();
            paint.setTextScaleX(1.0f);
        }

        // Draw hint label.
        final String hintLabel = key.getHintLabel();
        if (hintLabel != null) {
            paint.setTextSize(key.selectHintTextSize(params));
            paint.setColor(key.selectHintTextColor(params));
            // TODO: Should add a way to specify type face for hint letters
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            blendAlpha(paint, params.mAnimAlpha);
            float hintX;
            float hintBaseline;
            boolean shouldDrawHint = true;
            if (key.hasHintLabel()) {
                // The hint label is placed just right of the key label. Used mainly on
                // "phone number" layout.
                final float minGap = Math.max(1.0f, Math.min(2.0f, mKeyHintLetterPadding * 0.25f));
                final float maxHintRight = keyWidth - mKeyHintLetterPadding;
                final float minHintLeft = hasPrimaryBounds
                        ? Math.max(mKeyHintLetterPadding, mPrimaryLabelBounds.right + minGap)
                        : mKeyHintLetterPadding;
                final float availableWidth = maxHintRight - minHintLeft;
                final boolean alignBottom = key.isAlignHintLabelToBottom(mDefaultKeyLabelFlags);

                paint.setTextAlign(Align.LEFT);
                float hintTextSize = paint.getTextSize();
                float labelCharHeight = TypefaceUtils.getReferenceCharHeight(paint);
                final float labelCharWidth = TypefaceUtils.getReferenceCharWidth(paint);
                hintX = labelX + params.mHintLabelOffCenterRatio * labelCharWidth;
                hintBaseline = (alignBottom ? labelBaseline : centerY + labelCharHeight / 2.0f)
                        + params.mHintLabelVerticalAdjustment * labelCharHeight;
                computeRenderedTextBounds(hintLabel, hintX, hintBaseline, paint, mHintLabelBounds);

                if (availableWidth <= 0.0f || keyHeight <= 0) {
                    shouldDrawHint = false;
                } else if (!mHintLabelBounds.isEmpty() && (mHintLabelBounds.left < minHintLeft
                        || mHintLabelBounds.right > maxHintRight
                        || mHintLabelBounds.top < 0.0f
                        || mHintLabelBounds.bottom > keyHeight)) {
                    for (int attempt = 0; attempt < MAX_HINT_FIT_ATTEMPTS; attempt++) {
                        if (mHintLabelBounds.right > maxHintRight) {
                            final float dx = maxHintRight - mHintLabelBounds.right;
                            hintX += dx;
                            mHintLabelBounds.offset(dx, 0.0f);
                        }
                        if (mHintLabelBounds.left < minHintLeft) {
                            final float dx = Math.min(minHintLeft - mHintLabelBounds.left,
                                    maxHintRight - mHintLabelBounds.right);
                            hintX += dx;
                            mHintLabelBounds.offset(dx, 0.0f);
                        }
                        if (mHintLabelBounds.bottom > keyHeight) {
                            final float dy = Math.max(keyHeight - mHintLabelBounds.bottom,
                                    -mHintLabelBounds.top);
                            hintBaseline += dy;
                            mHintLabelBounds.offset(0.0f, dy);
                        }
                        if (mHintLabelBounds.top < 0.0f) {
                            final float dy = Math.min(-mHintLabelBounds.top,
                                    keyHeight - mHintLabelBounds.bottom);
                            hintBaseline += dy;
                            mHintLabelBounds.offset(0.0f, dy);
                        }
                        if (mHintLabelBounds.left >= minHintLeft - BOUNDS_EPSILON
                                && mHintLabelBounds.right <= maxHintRight + BOUNDS_EPSILON
                                && mHintLabelBounds.top >= -BOUNDS_EPSILON
                                && mHintLabelBounds.bottom <= keyHeight + BOUNDS_EPSILON) {
                            break;
                        }
                        final float curW = mHintLabelBounds.width();
                        final float curH = mHintLabelBounds.height();
                        float scale = 1.0f;
                        if (curW > availableWidth) {
                            scale = Math.min(scale, availableWidth / curW);
                        }
                        if (curH > keyHeight) {
                            scale = Math.min(scale, keyHeight / curH);
                        }
                        final float nextSize = (scale < 1.0f)
                                ? Math.min(hintTextSize * scale, hintTextSize - 1.0f)
                                : hintTextSize - 1.0f;
                        if (nextSize < 1.0f) {
                            shouldDrawHint = false;
                            break;
                        }
                        hintTextSize = nextSize;
                        paint.setTextSize(hintTextSize);
                        labelCharHeight = TypefaceUtils.getReferenceCharHeight(paint);
                        hintBaseline = (alignBottom ? labelBaseline
                                : centerY + labelCharHeight / 2.0f)
                                + params.mHintLabelVerticalAdjustment * labelCharHeight;
                        computeRenderedTextBounds(
                                hintLabel, hintX, hintBaseline, paint, mHintLabelBounds);
                    }
                    if (shouldDrawHint && (mHintLabelBounds.left < minHintLeft - BOUNDS_EPSILON
                            || mHintLabelBounds.right > maxHintRight + BOUNDS_EPSILON
                            || mHintLabelBounds.top < -BOUNDS_EPSILON
                            || mHintLabelBounds.bottom > keyHeight + BOUNDS_EPSILON)) {
                        shouldDrawHint = false;
                    }
                }
            } else {
                // Top-right corner hint: either hasShiftedLetterHint() or hasHintLetter().
                final boolean isShiftedHint = key.hasShiftedLetterHint();
                final float hintPadding = isShiftedHint
                        ? mKeyShiftedLetterHintPadding : mKeyHintLetterPadding;
                final float minGap = Math.max(1.0f, Math.min(2.0f, hintPadding * 0.25f));
                final float maxKeyRight = keyWidth - hintPadding;

                paint.setTextAlign(Align.CENTER);
                float hintTextSize = paint.getTextSize();
                hintX = computeTopRightHintX(
                        keyWidth, hintPadding, hintLabel, isShiftedHint, paint);
                hintBaseline = computeTopRightHintBaseline(
                        isShiftedHint, params.mHintLabelVerticalAdjustment, paint);
                computeRenderedTextBounds(hintLabel, hintX, hintBaseline, paint, mHintLabelBounds);

                final boolean hasHintBounds = !mHintLabelBounds.isEmpty();
                final boolean collidesPrimary = hasPrimaryBounds && hasHintBounds
                        && intersectsWithGap(mHintLabelBounds, mPrimaryLabelBounds, minGap);
                final boolean overflowsKey = hasHintBounds
                        && (mHintLabelBounds.left < hintPadding
                        || mHintLabelBounds.right > maxKeyRight
                        || mHintLabelBounds.top < 0.0f
                        || mHintLabelBounds.bottom > keyHeight);

                if (collidesPrimary || overflowsKey) {
                    final float hintWidth = mHintLabelBounds.width();
                    final float hintHeight = mHintLabelBounds.height();

                    final float rightZoneLeft = hasPrimaryBounds
                            ? Math.max(hintPadding, mPrimaryLabelBounds.right + minGap)
                            : hintPadding;
                    final float rightZoneW = maxKeyRight - rightZoneLeft;
                    final float scaleRight = (hintWidth > 0.0f && hintHeight > 0.0f
                            && rightZoneW > 0.0f && keyHeight > 0)
                            ? Math.min(1.0f,
                                    Math.min(rightZoneW / hintWidth, keyHeight / hintHeight))
                            : 0.0f;

                    final float aboveZoneW = maxKeyRight - hintPadding;
                    final float aboveZoneBottom = hasPrimaryBounds
                            ? Math.min(keyHeight, mPrimaryLabelBounds.top - minGap)
                            : keyHeight;
                    final float scaleAbove = (hasPrimaryBounds && hintWidth > 0.0f
                            && hintHeight > 0.0f && aboveZoneW > 0.0f && aboveZoneBottom > 0.0f)
                            ? Math.min(1.0f,
                                    Math.min(aboveZoneW / hintWidth, aboveZoneBottom / hintHeight))
                            : 0.0f;

                    final float bestScale = Math.max(scaleRight, scaleAbove);
                    if (bestScale <= 0.0f) {
                        shouldDrawHint = false;
                    } else {
                        final boolean useRightZone = scaleRight >= scaleAbove;
                        final float zoneLeft = useRightZone ? rightZoneLeft : hintPadding;
                        final float zoneBottom = useRightZone ? keyHeight : aboveZoneBottom;
                        final float zoneW = maxKeyRight - zoneLeft;

                        if (bestScale < 1.0f) {
                            hintTextSize = Math.max(1.0f, hintTextSize * bestScale);
                            paint.setTextSize(hintTextSize);
                        }

                        for (int attempt = 0; attempt < MAX_HINT_FIT_ATTEMPTS; attempt++) {
                            hintX = computeTopRightHintX(
                                    keyWidth, hintPadding, hintLabel, isShiftedHint, paint);
                            hintBaseline = computeTopRightHintBaseline(
                                    isShiftedHint, params.mHintLabelVerticalAdjustment, paint);
                            computeRenderedTextBounds(
                                    hintLabel, hintX, hintBaseline, paint, mHintLabelBounds);

                            if (mHintLabelBounds.right > maxKeyRight) {
                                final float dx = maxKeyRight - mHintLabelBounds.right;
                                hintX += dx;
                                mHintLabelBounds.offset(dx, 0.0f);
                            }
                            if (mHintLabelBounds.left < zoneLeft) {
                                final float dx = Math.min(zoneLeft - mHintLabelBounds.left,
                                        maxKeyRight - mHintLabelBounds.right);
                                hintX += dx;
                                mHintLabelBounds.offset(dx, 0.0f);
                            }
                            if (mHintLabelBounds.bottom > zoneBottom) {
                                final float dy = Math.max(zoneBottom - mHintLabelBounds.bottom,
                                        -mHintLabelBounds.top);
                                hintBaseline += dy;
                                mHintLabelBounds.offset(0.0f, dy);
                            }
                            if (mHintLabelBounds.top < 0.0f) {
                                final float dy = Math.min(-mHintLabelBounds.top,
                                        zoneBottom - mHintLabelBounds.bottom);
                                hintBaseline += dy;
                                mHintLabelBounds.offset(0.0f, dy);
                            }
                            if (mHintLabelBounds.left >= zoneLeft - BOUNDS_EPSILON
                                    && mHintLabelBounds.right <= maxKeyRight + BOUNDS_EPSILON
                                    && mHintLabelBounds.top >= -BOUNDS_EPSILON
                                    && mHintLabelBounds.bottom <= zoneBottom + BOUNDS_EPSILON) {
                                break;
                            }
                            final float curW = mHintLabelBounds.width();
                            final float curH = mHintLabelBounds.height();
                            float refine = 1.0f;
                            if (curW > zoneW) {
                                refine = Math.min(refine, zoneW / curW);
                            }
                            if (curH > zoneBottom) {
                                refine = Math.min(refine, zoneBottom / curH);
                            }
                            final float nextSize = (refine < 1.0f)
                                    ? Math.min(hintTextSize * refine, hintTextSize - 1.0f)
                                    : hintTextSize - 1.0f;
                            if (nextSize < 1.0f) {
                                shouldDrawHint = false;
                                break;
                            }
                            hintTextSize = nextSize;
                            paint.setTextSize(hintTextSize);
                        }
                        if (shouldDrawHint && (mHintLabelBounds.left < zoneLeft - BOUNDS_EPSILON
                                || mHintLabelBounds.right > maxKeyRight + BOUNDS_EPSILON
                                || mHintLabelBounds.top < -BOUNDS_EPSILON
                                || mHintLabelBounds.bottom > zoneBottom + BOUNDS_EPSILON)) {
                            shouldDrawHint = false;
                        }
                    }
                }
            }
            if (shouldDrawHint) {
                canvas.drawText(hintLabel, 0, hintLabel.length(), hintX, hintBaseline, paint);
            }
        }

        // Draw key icon.
        if (label == null && icon != null) {
            int iconHeight = icon.getIntrinsicHeight();
            int iconWidth = icon.getIntrinsicWidth();
            // Max 50% of height and max 70% of width
            final float scale = Math.min(0.5f * keyHeight / iconHeight, 0.7f * keyWidth / iconWidth);
            iconHeight = Math.round(iconHeight * scale);
            iconWidth = Math.round(iconWidth * scale);
            final int iconY;
            if (key.isAlignIconToBottom()) {
                iconY = keyHeight - iconHeight;
            } else {
                iconY = (keyHeight - iconHeight) / 2; // Align vertically center.
            }
            final int iconX = (keyWidth - iconWidth) / 2; // Align horizontally center.
            drawIcon(canvas, icon, iconX, iconY, iconWidth, iconHeight);
        }
    }

    private void computeRenderedTextBounds(final String text, final float x, final float baseline,
            final Paint paint, final RectF outBounds) {
        paint.getTextBounds(text, 0, text.length(), mTextBounds);
        final float originX;
        final Align align = paint.getTextAlign();
        if (align == Align.CENTER) {
            originX = x - paint.measureText(text) * 0.5f;
        } else if (align == Align.RIGHT) {
            originX = x - paint.measureText(text);
        } else {
            originX = x;
        }
        outBounds.set(originX + mTextBounds.left, baseline + mTextBounds.top,
                originX + mTextBounds.right, baseline + mTextBounds.bottom);
    }

    private static boolean intersectsWithGap(final RectF a, final RectF b, final float gap) {
        return a.left < b.right + gap && a.right > b.left - gap
                && a.top < b.bottom + gap && a.bottom > b.top - gap;
    }

    private float computeTopRightHintX(final int keyWidth, final float hintPadding,
            final String hintLabel, final boolean isShiftedHint, final Paint paint) {
        final float refWidth = isShiftedHint
                ? TypefaceUtils.getReferenceCharWidth(paint)
                : TypefaceUtils.getReferenceDigitWidth(paint);
        final float hintLabelWidth = TypefaceUtils.getStringWidth(hintLabel, paint);
        return keyWidth - hintPadding - Math.max(refWidth, hintLabelWidth) * 0.5f;
    }

    private float computeTopRightHintBaseline(final boolean isShiftedHint,
            final float verticalAdjustment, final Paint paint) {
        final float baseBaseline;
        if (isShiftedHint) {
            paint.getFontMetrics(mFontMetrics);
            baseBaseline = -mFontMetrics.top;
        } else {
            baseBaseline = -paint.ascent();
        }
        return baseBaseline + verticalAdjustment * TypefaceUtils.getReferenceCharHeight(paint);
    }

    protected static void drawIcon(final Canvas canvas, final Drawable icon,
            final int x, final int y, final int width, final int height) {
        canvas.translate(x, y);
        icon.setBounds(0, 0, width, height);
        icon.draw(canvas);
        canvas.translate(-x, -y);
    }

    public Paint newLabelPaint(final Key key) {
        final Paint paint = new Paint();
        paint.setAntiAlias(true);
        if (key == null) {
            paint.setTypeface(mKeyDrawParams.mTypeface);
            paint.setTextSize(mKeyDrawParams.mLabelSize);
        } else {
            paint.setColor(key.selectTextColor(mKeyDrawParams));
            paint.setTypeface(key.selectTypeface(mKeyDrawParams));
            paint.setTextSize(key.selectTextSize(mKeyDrawParams));
        }
        return paint;
    }

    /**
     * Requests a redraw of the entire keyboard. Calling {@link #invalidate} is not sufficient
     * because the keyboard renders the keys to an off-screen buffer and an invalidate() only
     * draws the cached buffer.
     * @see #invalidateKey(Key)
     */
    public void invalidateAllKeys() {
        mInvalidatedKeys.clear();
        mInvalidateAllKeys = true;
        invalidate();
    }

    /**
     * Invalidates a key so that it will be redrawn on the next repaint. Use this method if only
     * one key is changing it's content. Any changes that affect the position or size of the key
     * may not be honored.
     * @param key key in the attached {@link Keyboard}.
     * @see #invalidateAllKeys
     */
    public void invalidateKey(final Key key) {
        if (mInvalidateAllKeys || key == null) {
            return;
        }
        mInvalidatedKeys.add(key);
        final int x = key.getX() + getPaddingLeft();
        final int y = key.getY() + getPaddingTop();
        invalidate(x, y, x + key.getWidth(), y + key.getHeight());
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        freeOffscreenBuffer();
    }

    public void deallocateMemory() {
        freeOffscreenBuffer();
    }
}

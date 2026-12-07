/*
 * Copyright (C) 2026 Simple Keyboard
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
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.test.InstrumentationTestCase;
import android.text.InputType;
import android.util.DisplayMetrics;
import android.view.ContextThemeWrapper;
import android.view.inputmethod.EditorInfo;

import java.util.ArrayList;
import java.util.List;

import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.compat.PreferenceManagerCompat;
import rkr.simplekeyboard.inputmethod.keyboard.internal.KeyDrawParams;
import rkr.simplekeyboard.inputmethod.keyboard.internal.KeyPreviewView;
import rkr.simplekeyboard.inputmethod.keyboard.internal.KeyVisualAttributes;
import rkr.simplekeyboard.inputmethod.latin.InputAttributes;
import rkr.simplekeyboard.inputmethod.latin.RichInputMethodManager;
import rkr.simplekeyboard.inputmethod.latin.Subtype;
import rkr.simplekeyboard.inputmethod.latin.common.Constants;
import rkr.simplekeyboard.inputmethod.latin.settings.Settings;
import rkr.simplekeyboard.inputmethod.latin.settings.SettingsValues;
import rkr.simplekeyboard.inputmethod.latin.utils.LocaleResourceUtils;

public class KeyboardFontScaleTest extends InstrumentationTestCase {
    private static final float[] TEST_SCALES = { 0.50f, 0.75f, 1.00f };

    private Context mTargetContext;
    private SharedPreferences mPrefs;
    private boolean mHadOriginalFontScale;
    private float mOriginalFontScale;
    private String mOriginalSubtypes;

    @Override
    protected void setUp() throws Exception {
        super.setUp();
        mTargetContext = getInstrumentation().getTargetContext();
        mPrefs = PreferenceManagerCompat.getDeviceSharedPreferences(mTargetContext);
        mHadOriginalFontScale = mPrefs.contains(Settings.PREF_KEYBOARD_FONT_SCALE);
        mOriginalFontScale = mPrefs.getFloat(
                Settings.PREF_KEYBOARD_FONT_SCALE, SettingsValues.DEFAULT_SIZE_SCALE);
        mOriginalSubtypes = Settings.readPrefSubtypes(mPrefs);
        mPrefs.edit().remove(Settings.PREF_KEYBOARD_FONT_SCALE).commit();

        RichInputMethodManager.init(mTargetContext);
        LocaleResourceUtils.init(mTargetContext);
        KeyboardLayoutSet.onKeyboardThemeChanged();
    }

    @Override
    protected void tearDown() throws Exception {
        final SharedPreferences.Editor editor = mPrefs.edit();
        if (mHadOriginalFontScale) {
            editor.putFloat(Settings.PREF_KEYBOARD_FONT_SCALE, mOriginalFontScale);
        } else {
            editor.remove(Settings.PREF_KEYBOARD_FONT_SCALE);
        }
        editor.putString(Settings.PREF_ENABLED_SUBTYPES, mOriginalSubtypes);
        editor.commit();
        RichInputMethodManager.getInstance().reloadSubtypes(mTargetContext);
        super.tearDown();
    }

    private Context createThemedContext(final float systemFontScale) {
        final Configuration config = new Configuration(
                mTargetContext.getResources().getConfiguration());
        config.fontScale = systemFontScale;
        config.orientation = Configuration.ORIENTATION_PORTRAIT;
        config.screenWidthDp = 360;
        config.screenHeightDp = 800;
        config.smallestScreenWidthDp = 360;
        config.densityDpi = DisplayMetrics.DENSITY_XHIGH;
        final Context configCtx = mTargetContext.createConfigurationContext(config);
        return new ContextThemeWrapper(configCtx, R.style.KeyboardTheme_LXX_Light);
    }

    private Keyboard buildKeyboard(final Context context, final String locale,
            final String layoutSetName, final int widthPx, final int heightPx) {
        KeyboardLayoutSet.onKeyboardThemeChanged();
        final EditorInfo editorInfo = new EditorInfo();
        editorInfo.inputType = InputType.TYPE_CLASS_TEXT;
        final Subtype subtype = new Subtype(locale, layoutSetName, 0, false, context.getResources());
        final KeyboardLayoutSet layoutSet = new KeyboardLayoutSet.Builder(context, editorInfo)
                .setKeyboardTheme(KeyboardTheme.THEME_ID_LIGHT)
                .setKeyboardGeometry(widthPx, heightPx, 0)
                .setSubtype(subtype)
                .setLanguageSwitchKeyEnabled(true)
                .setShowSpecialChars(true)
                .setShowNumberRow(false)
                .build();
        return layoutSet.getKeyboard(KeyboardId.ELEMENT_ALPHABET);
    }

    private void setKeyboardFontScalePref(final float scale) {
        mPrefs.edit().putFloat(Settings.PREF_KEYBOARD_FONT_SCALE, scale).commit();
    }

    public void testDefaultPreferenceBoundsAndBackwardCompatibility() {
        final Resources res = mTargetContext.getResources();
        assertEquals(50, res.getInteger(R.integer.config_min_keyboard_font_scale));
        assertEquals(100, res.getInteger(R.integer.config_max_keyboard_font_scale));
        assertEquals(5, res.getInteger(R.integer.config_keyboard_font_scale_step));

        // Unset preference defaults cleanly to 100% (1.0f).
        assertFalse(mPrefs.contains(Settings.PREF_KEYBOARD_FONT_SCALE));
        assertEquals(1.0f, Settings.readKeyboardFontScale(mPrefs, SettingsValues.DEFAULT_SIZE_SCALE),
                0.0001f);

        // Invalid non-positive stored values fall back safely to default.
        setKeyboardFontScalePref(0.0f);
        assertEquals(1.0f, Settings.readKeyboardFontScale(mPrefs, SettingsValues.DEFAULT_SIZE_SCALE),
                0.0001f);
        setKeyboardFontScalePref(-0.5f);
        assertEquals(1.0f, Settings.readKeyboardFontScale(mPrefs, SettingsValues.DEFAULT_SIZE_SCALE),
                0.0001f);

        // Valid persisted values propagate into SettingsValues and reset cleanly when removed.
        setKeyboardFontScalePref(0.75f);
        final InputAttributes inputAttributes = new InputAttributes(new EditorInfo(), false);
        final SettingsValues values75 = new SettingsValues(mPrefs, res, inputAttributes);
        assertEquals(0.75f, values75.mKeyboardFontScale, 0.0001f);

        mPrefs.edit().remove(Settings.PREF_KEYBOARD_FONT_SCALE).commit();
        final SettingsValues valuesDefault = new SettingsValues(mPrefs, res, inputAttributes);
        assertEquals(1.0f, valuesDefault.mKeyboardFontScale, 0.0001f);
    }

    public void testDefaultMatchesUpstreamAndIgnoresSystemFontScale() throws Throwable {
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                final Context ctxSystem100 = createThemedContext(1.0f);
                final Context ctxSystem180 = createThemedContext(1.8f);
                final int widthPx = 720;
                final int heightPx = 445;

                final Keyboard en100 = buildKeyboard(ctxSystem100, "en_US", "qwerty",
                        widthPx, heightPx);
                final Keyboard en180 = buildKeyboard(ctxSystem180, "en_US", "qwerty",
                        widthPx, heightPx);

                final MainKeyboardView view100 = new MainKeyboardView(ctxSystem100, null);
                final MainKeyboardView view180 = new MainKeyboardView(ctxSystem180, null);
                view100.setKeyboard(en100);
                view180.setKeyboard(en180);

                final KeyDrawParams p100 = view100.getKeyDrawParams();
                final KeyDrawParams p180 = view180.getKeyDrawParams();
                final Resources res = ctxSystem100.getResources();
                final int keyH = en100.mMostCommonKeyHeight;
                final int keyW = en100.mMostCommonKeyWidth;

                assertEquals((int)Math.min(
                                keyH * res.getFraction(R.fraction.config_key_letter_height_lxx, 1, 1),
                                keyW * res.getFraction(R.fraction.config_key_letter_width_lxx, 1, 1)),
                        p100.mLetterSize);
                assertEquals((int)(keyH * res.getFraction(R.fraction.config_key_label_ratio_lxx, 1, 1)),
                        p100.mLabelSize);
                assertEquals((int)(keyH * res.getFraction(R.fraction.config_key_hint_letter_ratio_lxx, 1, 1)),
                        p100.mHintLetterSize);
                assertEquals((int)(keyH * res.getFraction(R.fraction.config_key_shifted_letter_hint_ratio_lxx, 1, 1)),
                        p100.mShiftedLetterHintSize);
                assertEquals((int)(keyH * res.getFraction(R.fraction.config_key_preview_text_ratio, 1, 1)),
                        p100.mPreviewTextSize);

                // Android system font scale must not alter keyboard text sizes.
                assertEquals(p100.mLetterSize, p180.mLetterSize);
                assertEquals(p100.mLabelSize, p180.mLabelSize);
                assertEquals(p100.mLargeLetterSize, p180.mLargeLetterSize);
                assertEquals(p100.mHintLetterSize, p180.mHintLetterSize);
                assertEquals(p100.mShiftedLetterHintSize, p180.mShiftedLetterHintSize);
                assertEquals(p100.mHintLabelSize, p180.mHintLabelSize);
                assertEquals(p100.mPreviewTextSize, p180.mPreviewTextSize);
            }
        });
    }

    public void testFontScaleAppliesAcrossAllTextSurfacesWithoutDoubleScalingOrStaleState()
            throws Throwable {
        // Enable two subtypes so spacebar language label is rendered.
        mPrefs.edit().putString(Settings.PREF_ENABLED_SUBTYPES, "en_US:qwerty;th:thai").commit();
        RichInputMethodManager.getInstance().reloadSubtypes(mTargetContext);

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                final Context ctx = createThemedContext(1.0f);
                final Resources res = ctx.getResources();
                final int widthPx = 720;
                final int heightPx = 445;

                final Keyboard enKbd = buildKeyboard(ctx, "en_US", "qwerty", widthPx, heightPx);
                final Keyboard thKbd = buildKeyboard(ctx, "th", "thai", widthPx, heightPx);
                final MainKeyboardView view = new MainKeyboardView(ctx, null);
                final KeyPreviewView previewView = new KeyPreviewView(ctx, null);

                final float enLetterHeightRatio = res.getFraction(
                        R.fraction.config_key_letter_height_lxx, 1, 1);
                final float enLetterWidthRatio = res.getFraction(
                        R.fraction.config_key_letter_width_lxx, 1, 1);
                final float enLabelRatio = res.getFraction(
                        R.fraction.config_key_label_ratio_lxx, 1, 1);
                final float enLargeRatio = res.getFraction(
                        R.fraction.config_key_large_letter_ratio_lxx, 1, 1);
                final float enHintRatio = res.getFraction(
                        R.fraction.config_key_hint_letter_ratio_lxx, 1, 1);
                final float enHintLabelRatio = res.getFraction(
                        R.fraction.config_key_hint_label_ratio_lxx, 1, 1);
                final float enShiftHintRatio = res.getFraction(
                        R.fraction.config_key_shifted_letter_hint_ratio_lxx, 1, 1);
                final float enPreviewRatio = res.getFraction(
                        R.fraction.config_key_preview_text_ratio, 1, 1);
                final float spacebarRatio = res.getFraction(
                        R.fraction.config_language_on_spacebar_text_ratio, 1, 1);
                final float fiveRowShiftHintRatio = res.getFraction(
                        R.fraction.config_key_shifted_letter_hint_ratio_5row, 1, 1);

                final Key letterKey = enKbd.getKey('q');
                final Key spaceKey = enKbd.getKey(Constants.CODE_SPACE);
                assertNotNull(letterKey);
                assertNotNull(spaceKey);

                for (final float scale : TEST_SCALES) {
                    setKeyboardFontScalePref(scale);

                    // 1) English keyboard: verify all KeyDrawParams roles scale linearly once.
                    view.setKeyboard(enKbd);
                    assertEquals(scale, view.getFontScale(), 0.0001f);
                    final KeyDrawParams enParams = view.getKeyDrawParams();
                    final int enH = enKbd.mMostCommonKeyHeight;
                    final int enW = enKbd.mMostCommonKeyWidth;
                    final int expectedEnLetterSize = (int)(Math.min(
                            enH * enLetterHeightRatio, enW * enLetterWidthRatio) * scale);
                    assertEquals(expectedEnLetterSize, enParams.mLetterSize);
                    assertEquals((int)(enH * enLabelRatio * scale), enParams.mLabelSize);
                    assertEquals((int)(enH * enLargeRatio * scale), enParams.mLargeLetterSize);
                    assertEquals((int)(enH * enHintRatio * scale), enParams.mHintLetterSize);
                    assertEquals((int)(enH * enHintLabelRatio * scale), enParams.mHintLabelSize);
                    assertEquals((int)(enH * enShiftHintRatio * scale),
                            enParams.mShiftedLetterHintSize);
                    assertEquals((int)(enH * enPreviewRatio * scale), enParams.mPreviewTextSize);

                    // Repeated setKeyboard at the same scale must not double-scale.
                    view.setKeyboard(enKbd);
                    assertEquals(expectedEnLetterSize,
                            view.getKeyDrawParams().mLetterSize);

                    // Per-key mayCloneAndUpdateParams must not double-scale inherited sizes.
                    final android.content.res.TypedArray keyAttr = ctx.obtainStyledAttributes(
                            null, R.styleable.Keyboard_Key, 0, 0);
                    final KeyVisualAttributes emptyOverride;
                    try {
                        emptyOverride = KeyVisualAttributes.newInstance(keyAttr);
                    } finally {
                        keyAttr.recycle();
                    }
                    final KeyDrawParams cloned = view.getKeyDrawParams().mayCloneAndUpdateParams(
                            letterKey.getHeight(), letterKey.getWidth(), emptyOverride);
                    assertEquals(enParams.mLetterSize, cloned.mLetterSize);
                    assertEquals(enParams.mHintLetterSize, cloned.mHintLetterSize);

                    // 2) Key preview text scales with mPreviewTextSize.
                    previewView.setPreviewVisual(letterKey, enKbd.mIconsSet, enParams, 0);
                    assertEquals((float) enParams.mPreviewTextSize, previewView.getTextSize(),
                            0.01f);

                    // 3) Spacebar language label scales with mFontScale.
                    final List<Float> spaceTextSizes = recordDrawTextSizes(view, spaceKey);
                    assertFalse("Expected spacebar language text draw at scale=" + scale,
                            spaceTextSizes.isEmpty());
                    assertEquals(enH * spacebarRatio * scale, spaceTextSizes.get(0), 0.01f);

                    // 4) Thai 5-row layout overrides (keyShiftedLetterHintRatio)
                    // scale once and inherit theme ratios without double scaling.
                    view.setKeyboard(thKbd);
                    final KeyDrawParams thParams = view.getKeyDrawParams();
                    final int thH = thKbd.mMostCommonKeyHeight;
                    final int thW = thKbd.mMostCommonKeyWidth;
                    assertEquals((int)(Math.min(
                                    thH * enLetterHeightRatio, thW * enLetterWidthRatio) * scale),
                            thParams.mLetterSize);
                    assertEquals((int)(thH * fiveRowShiftHintRatio * scale),
                            thParams.mShiftedLetterHintSize);
                    assertEquals((int)(thH * enHintRatio * scale), thParams.mHintLetterSize);

                    // 5) MoreKeysKeyboardView (long-press popup) also picks up fontScale.
                    final MoreKeysKeyboard.Builder mkBuilder = new MoreKeysKeyboard.Builder(
                            ctx, letterKey, enKbd, false, 0, 0, view.newLabelPaint(letterKey));
                    final MoreKeysKeyboard mk = mkBuilder.build();
                    final MoreKeysKeyboardView mkView = new MoreKeysKeyboardView(ctx, null);
                    mkView.setKeyboard(mk);
                    assertEquals(scale, mkView.getFontScale(), 0.0001f);
                    assertEquals((int)(Math.min(
                                    mk.mMostCommonKeyHeight * enLetterHeightRatio,
                                    mk.mMostCommonKeyWidth * enLetterWidthRatio) * scale),
                            mkView.getKeyDrawParams().mLetterSize);
                }

                // Resetting preference to default restores exact 100% sizes with no stale state.
                mPrefs.edit().remove(Settings.PREF_KEYBOARD_FONT_SCALE).commit();
                view.setKeyboard(enKbd);
                assertEquals(1.0f, view.getFontScale(), 0.0001f);
                assertEquals((int)Math.min(
                                enKbd.mMostCommonKeyHeight * enLetterHeightRatio,
                                enKbd.mMostCommonKeyWidth * enLetterWidthRatio),
                        view.getKeyDrawParams().mLetterSize);
            }
        });
    }

    public void testKeyboardGeometryTouchTargetsAndIconsUnchangedAcrossFontScales()
            throws Throwable {
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                final Context ctx = createThemedContext(1.0f);
                final int widthPx = 720;
                final int heightPx = 445;

                setKeyboardFontScalePref(1.0f);
                final Keyboard kbd100 = buildKeyboard(ctx, "en_US", "qwerty", widthPx, heightPx);
                final MainKeyboardView view = new MainKeyboardView(ctx, null);
                view.setKeyboard(kbd100);
                final Key delete100 = kbd100.getKey(Constants.CODE_DELETE);
                assertNotNull(delete100);
                final Rect iconBounds100 = drawIconBounds(view, delete100);

                for (final float scale : new float[] { 0.50f, 0.75f }) {
                    setKeyboardFontScalePref(scale);
                    final Keyboard kbdScaled = buildKeyboard(ctx, "en_US", "qwerty",
                            widthPx, heightPx);
                    assertEquals(kbd100.mOccupiedWidth, kbdScaled.mOccupiedWidth);
                    assertEquals(kbd100.mOccupiedHeight, kbdScaled.mOccupiedHeight);
                    assertEquals(kbd100.mMostCommonKeyWidth, kbdScaled.mMostCommonKeyWidth);
                    assertEquals(kbd100.mMostCommonKeyHeight, kbdScaled.mMostCommonKeyHeight);

                    final List<Key> keys100 = kbd100.getSortedKeys();
                    final List<Key> keysScaled = kbdScaled.getSortedKeys();
                    assertEquals(keys100.size(), keysScaled.size());
                    for (int i = 0; i < keys100.size(); i++) {
                        final Key a = keys100.get(i);
                        final Key b = keysScaled.get(i);
                        assertEquals(a.getX(), b.getX());
                        assertEquals(a.getY(), b.getY());
                        assertEquals(a.getWidth(), b.getWidth());
                        assertEquals(a.getHeight(), b.getHeight());
                    }

                    view.setKeyboard(kbdScaled);
                    final Key deleteScaled = kbdScaled.getKey(Constants.CODE_DELETE);
                    assertNotNull(deleteScaled);
                    final Rect iconBoundsScaled = drawIconBounds(view, deleteScaled);
                    assertEquals("Icon bounds must not change with keyboard font scale=" + scale,
                            iconBounds100, iconBoundsScaled);
                }
            }
        });
    }

    private static List<Float> recordDrawTextSizes(final KeyboardView view, final Key key) {
        final KeyDrawParams params = view.getKeyDrawParams().mayCloneAndUpdateParams(
                key.getHeight(), key.getWidth(), key.getVisualAttributes());
        params.mAnimAlpha = Constants.Color.ALPHA_OPAQUE;
        final Paint paint = new Paint();
        paint.setAntiAlias(true);
        final List<Float> sizes = new ArrayList<>();
        final Bitmap bitmap = Bitmap.createBitmap(
                Math.max(1, key.getWidth()), Math.max(1, key.getHeight()), Bitmap.Config.ARGB_8888);
        final Canvas canvas = new Canvas(bitmap) {
            @Override
            public void drawText(final String text, final float x, final float y,
                    final Paint p) {
                sizes.add(p.getTextSize());
                super.drawText(text, x, y, p);
            }

            @Override
            public void drawText(final String text, final int start, final int end,
                    final float x, final float y, final Paint p) {
                sizes.add(p.getTextSize());
                super.drawText(text, start, end, x, y, p);
            }
        };
        try {
            view.onDrawKeyTopVisuals(key, canvas, paint, params);
        } finally {
            bitmap.recycle();
        }
        return sizes;
    }

    private static Rect drawIconBounds(final KeyboardView view, final Key key) {
        final KeyDrawParams params = view.getKeyDrawParams().mayCloneAndUpdateParams(
                key.getHeight(), key.getWidth(), key.getVisualAttributes());
        params.mAnimAlpha = Constants.Color.ALPHA_OPAQUE;
        final Paint paint = new Paint();
        paint.setAntiAlias(true);
        final Bitmap bitmap = Bitmap.createBitmap(
                Math.max(1, key.getWidth()), Math.max(1, key.getHeight()), Bitmap.Config.ARGB_8888);
        final Canvas canvas = new Canvas(bitmap);
        try {
            view.onDrawKeyTopVisuals(key, canvas, paint, params);
            final Drawable icon = key.getIcon(view.getKeyboard().mIconsSet, params.mAnimAlpha);
            assertNotNull(icon);
            return new Rect(icon.getBounds());
        } finally {
            bitmap.recycle();
        }
    }
}

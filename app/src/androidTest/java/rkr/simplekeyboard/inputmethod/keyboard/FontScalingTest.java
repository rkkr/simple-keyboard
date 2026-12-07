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
import android.content.res.Configuration;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.test.InstrumentationTestCase;
import android.text.InputType;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.inputmethod.EditorInfo;

import java.util.List;

import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.keyboard.internal.KeyDrawParams;
import rkr.simplekeyboard.inputmethod.keyboard.internal.KeyPreviewView;
import rkr.simplekeyboard.inputmethod.keyboard.internal.KeyVisualAttributes;
import rkr.simplekeyboard.inputmethod.keyboard.internal.KeyboardIconsSet;
import rkr.simplekeyboard.inputmethod.latin.RichInputMethodManager;
import rkr.simplekeyboard.inputmethod.latin.Subtype;
import rkr.simplekeyboard.inputmethod.latin.common.Constants;
import rkr.simplekeyboard.inputmethod.latin.utils.LocaleResourceUtils;
import rkr.simplekeyboard.inputmethod.latin.utils.ResourceUtils;
import rkr.simplekeyboard.inputmethod.latin.utils.TypefaceUtils;

public class FontScalingTest extends InstrumentationTestCase {
    private static final int TEST_KEYBOARD_WIDTH = 1080;
    private static final int TEST_KEYBOARD_HEIGHT = 720;

    private Context mTargetContext;

    @Override
    protected void setUp() throws Exception {
        super.setUp();
        mTargetContext = getInstrumentation().getTargetContext();
        RichInputMethodManager.init(mTargetContext);
        LocaleResourceUtils.init(mTargetContext);
        KeyboardLayoutSet.onKeyboardThemeChanged();
        KeyPreviewView.clearTextCache();
    }

    private Context createThemedContext(final float fontScale) {
        final Configuration config = new Configuration(
                mTargetContext.getResources().getConfiguration());
        config.fontScale = fontScale;
        final Context scaledContext = mTargetContext.createConfigurationContext(config);
        return new ContextThemeWrapper(scaledContext, R.style.KeyboardTheme_LXX_Light);
    }

    private Keyboard buildKeyboard(final Context context, final String locale,
            final String layoutSetName, final int inputType, final int elementId,
            final int width, final int height, final boolean showSpecialChars,
            final boolean showNumberRow) {
        KeyboardLayoutSet.onKeyboardThemeChanged();
        final EditorInfo editorInfo = new EditorInfo();
        editorInfo.inputType = inputType;
        final Subtype subtype = new Subtype(locale, layoutSetName, 0, false, context.getResources());
        final KeyboardLayoutSet layoutSet = new KeyboardLayoutSet.Builder(context, editorInfo)
                .setKeyboardTheme(KeyboardTheme.THEME_ID_LIGHT)
                .setKeyboardGeometry(width, height, 0)
                .setSubtype(subtype)
                .setLanguageSwitchKeyEnabled(true)
                .setShowSpecialChars(showSpecialChars)
                .setShowNumberRow(showNumberRow)
                .build();
        return layoutSet.getKeyboard(elementId);
    }

    private KeyVisualAttributes obtainDefaultKeyVisualAttributes(final Context themedContext) {
        final TypedArray keyAttr = themedContext.obtainStyledAttributes(
                null, R.styleable.Keyboard_Key, R.attr.keyboardViewStyle, R.style.KeyboardView);
        try {
            return KeyVisualAttributes.newInstance(keyAttr);
        } finally {
            keyAttr.recycle();
        }
    }

    public void testScaleTextSizePreservesExactSizeAtDefaultScale() {
        final Resources res100 = createThemedContext(1.0f).getResources();
        final float[] baseSizes = { 10.0f, 24.2f, 72.6f, 73.0f, 118.8f };
        for (final float base : baseSizes) {
            assertEquals(base, ResourceUtils.scaleTextSize(base, res100), 0.0f);
            assertEquals(base, ResourceUtils.scaleAndClampTextSize(base, base * 0.8f, res100), 0.0f);
            assertEquals(base, ResourceUtils.scaleAndClampTextSize(base, base * 1.5f, res100), 0.0f);
        }
    }

    public void testScaleTextSizeMatchesNativeApiAndNonLinearCurveOnApi34Plus() {
        final Resources res085 = createThemedContext(0.85f).getResources();
        final Resources res100 = createThemedContext(1.0f).getResources();
        final Resources res130 = createThemedContext(1.3f).getResources();
        final Resources res200 = createThemedContext(2.0f).getResources();

        final float density = res100.getDisplayMetrics().density;
        final float smallBasePx = 12.0f * density;
        final float largeBasePx = 36.0f * density;

        final float small085 = ResourceUtils.scaleTextSize(smallBasePx, res085);
        final float small100 = ResourceUtils.scaleTextSize(smallBasePx, res100);
        final float small130 = ResourceUtils.scaleTextSize(smallBasePx, res130);
        final float small200 = ResourceUtils.scaleTextSize(smallBasePx, res200);

        assertTrue("0.85x scale should shrink text", small085 < small100);
        assertTrue("1.3x scale should enlarge text", small130 > small100);
        assertTrue("2.0x scale should enlarge text beyond 1.3x", small200 > small130);

        // Verify exact equivalence with Android's native TypedValue.applyDimension(COMPLEX_UNIT_SP).
        final DisplayMetrics dm200 = res200.getDisplayMetrics();
        final float expectedSmall200 = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, 12.0f, dm200);
        final float expectedLarge200 = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, 36.0f, dm200);
        assertEquals(expectedSmall200, small200, 0.01f);
        assertEquals(expectedLarge200, ResourceUtils.scaleTextSize(largeBasePx, res200), 0.01f);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            final float smallMultiplier = small200 / smallBasePx;
            final float largeMultiplier =
                    ResourceUtils.scaleTextSize(largeBasePx, res200) / largeBasePx;
            assertTrue("Android 14+ non-linear scaling should scale small text more than large text",
                    smallMultiplier > largeMultiplier);
        }
    }

    public void testKeyDrawParamsScalesAllRolesWithoutDoubleScaling() {
        final Context ctx100 = createThemedContext(1.0f);
        final Context ctx085 = createThemedContext(0.85f);
        final Context ctx200 = createThemedContext(2.0f);

        final KeyVisualAttributes attr100 = obtainDefaultKeyVisualAttributes(ctx100);
        final KeyVisualAttributes attr200 = obtainDefaultKeyVisualAttributes(ctx200);
        final int keyHeight = 140;

        final KeyDrawParams params100 = new KeyDrawParams();
        params100.updateParams(keyHeight, attr100, ctx100.getResources());

        assertEquals((int)(keyHeight * attr100.mLetterRatio), params100.mLetterSize);
        assertEquals((int)(keyHeight * attr100.mLabelRatio), params100.mLabelSize);
        assertEquals((int)(keyHeight * attr100.mLargeLetterRatio), params100.mLargeLetterSize);
        assertEquals((int)(keyHeight * attr100.mHintLetterRatio), params100.mHintLetterSize);
        assertEquals((int)(keyHeight * attr100.mShiftedLetterHintRatio),
                params100.mShiftedLetterHintSize);
        assertEquals((int)(keyHeight * attr100.mHintLabelRatio), params100.mHintLabelSize);
        assertEquals((int)(keyHeight * attr100.mPreviewTextRatio), params100.mPreviewTextSize);

        final KeyDrawParams params085 = new KeyDrawParams();
        params085.updateParams(keyHeight, attr100, ctx085.getResources());
        assertTrue(params085.mLetterSize < params100.mLetterSize);
        assertTrue(params085.mLabelSize < params100.mLabelSize);
        assertTrue(params085.mLargeLetterSize < params100.mLargeLetterSize);
        assertTrue(params085.mHintLetterSize < params100.mHintLetterSize);
        assertTrue(params085.mShiftedLetterHintSize < params100.mShiftedLetterHintSize);
        assertTrue(params085.mHintLabelSize < params100.mHintLabelSize);
        assertTrue(params085.mPreviewTextSize < params100.mPreviewTextSize);

        final KeyDrawParams params200 = new KeyDrawParams();
        params200.updateParams(keyHeight, attr200, ctx200.getResources());
        assertTrue(params200.mLetterSize > params100.mLetterSize);
        assertTrue(params200.mLabelSize > params100.mLabelSize);
        assertTrue(params200.mLargeLetterSize >= params100.mLargeLetterSize);
        assertTrue(params200.mHintLetterSize > params100.mHintLetterSize);
        assertTrue(params200.mShiftedLetterHintSize > params100.mShiftedLetterHintSize);
        assertTrue(params200.mHintLabelSize > params100.mHintLabelSize);
        assertTrue(params200.mPreviewTextSize > params100.mPreviewTextSize);

        // Key-face sizes must remain bounded within keyHeight to avoid vertical clipping.
        assertTrue(params200.mLetterSize <= keyHeight);
        assertTrue(params200.mLabelSize <= keyHeight);
        assertTrue(params200.mLargeLetterSize <= keyHeight);
        assertTrue(params200.mHintLetterSize < keyHeight);
        assertTrue(params200.mShiftedLetterHintSize < keyHeight);
        assertTrue(params200.mHintLabelSize < keyHeight);

        // Repeated updateParams / mayCloneAndUpdateParams calls must NOT double-scale.
        final int letter200 = params200.mLetterSize;
        final int label200 = params200.mLabelSize;
        final int hint200 = params200.mHintLetterSize;
        final int preview200 = params200.mPreviewTextSize;

        params200.updateParams(keyHeight, attr200, ctx200.getResources());
        assertEquals(letter200, params200.mLetterSize);
        assertEquals(label200, params200.mLabelSize);
        assertEquals(hint200, params200.mHintLetterSize);
        assertEquals(preview200, params200.mPreviewTextSize);

        // Partial keyboard override (5-row Thai overrides letter & shifted hint, leaves others).
        final Keyboard thaiKeyboard = buildKeyboard(ctx200, "th", "thai",
                InputType.TYPE_CLASS_TEXT, KeyboardId.ELEMENT_ALPHABET,
                TEST_KEYBOARD_WIDTH, TEST_KEYBOARD_HEIGHT, true, false);
        final KeyDrawParams cloned = params200.mayCloneAndUpdateParams(
                keyHeight, thaiKeyboard.mKeyVisualAttributes, ctx200.getResources());
        assertEquals("Unoverridden label size must not double-scale", label200, cloned.mLabelSize);
        assertEquals("Unoverridden preview size must not double-scale",
                preview200, cloned.mPreviewTextSize);
        assertTrue("Overridden shifted hint size must stay bounded",
                cloned.mShiftedLetterHintSize > 0 && cloned.mShiftedLetterHintSize < keyHeight);
    }

    public void testConfigurationChangeRefreshesWithoutDoubleScalingOrGeometryDrift()
            throws Throwable {
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                final Context ctx100 = createThemedContext(1.0f);
                final Context ctx200 = createThemedContext(2.0f);

                final Keyboard kbd100 = buildKeyboard(ctx100, "en_US", "qwerty",
                        InputType.TYPE_CLASS_TEXT, KeyboardId.ELEMENT_ALPHABET,
                        TEST_KEYBOARD_WIDTH, TEST_KEYBOARD_HEIGHT, true, false);
                final Keyboard kbd200 = buildKeyboard(ctx200, "en_US", "qwerty",
                        InputType.TYPE_CLASS_TEXT, KeyboardId.ELEMENT_ALPHABET,
                        TEST_KEYBOARD_WIDTH, TEST_KEYBOARD_HEIGHT, true, false);

                // Keyboard geometry and key touch targets must be preserved identically across
                // font scales.
                assertEquals(kbd100.mOccupiedWidth, kbd200.mOccupiedWidth);
                assertEquals(kbd100.mOccupiedHeight, kbd200.mOccupiedHeight);
                assertEquals(kbd100.mMostCommonKeyHeight, kbd200.mMostCommonKeyHeight);
                assertEquals(kbd100.mMostCommonKeyWidth, kbd200.mMostCommonKeyWidth);
                final List<Key> keys100 = kbd100.getSortedKeys();
                final List<Key> keys200 = kbd200.getSortedKeys();
                assertEquals(keys100.size(), keys200.size());
                for (int i = 0; i < keys100.size(); i++) {
                    final Key a = keys100.get(i);
                    final Key b = keys200.get(i);
                    assertEquals(a.getX(), b.getX());
                    assertEquals(a.getY(), b.getY());
                    assertEquals(a.getWidth(), b.getWidth());
                    assertEquals(a.getHeight(), b.getHeight());
                    assertEquals(a.getCode(), b.getCode());
                    assertTrue(b.isOnKey(
                            a.getX() + a.getWidth() / 2, a.getY() + a.getHeight() / 2));
                }

                // Simulate live configuration changes on a single KeyboardView instance.
                final MainKeyboardView view = new MainKeyboardView(ctx100, null);
                view.setKeyboard(kbd100);
                final float labelSize100 = view.newLabelPaint(null).getTextSize();
                final int letterSize100 = view.getKeyDrawParams().mLetterSize;

                // Mutate the view's Resources configuration in-place as Android does on config
                // change.
                final Resources viewRes = view.getResources();
                final Configuration updatedConf = new Configuration(viewRes.getConfiguration());
                final DisplayMetrics dm200 = ctx200.getResources().getDisplayMetrics();
                updatedConf.fontScale = 2.0f;
                viewRes.updateConfiguration(updatedConf, dm200);

                view.onConfigurationChanged();
                final float labelSize200First = view.newLabelPaint(null).getTextSize();
                final int letterSize200First = view.getKeyDrawParams().mLetterSize;
                assertTrue("Label size should grow after config change to 2.0x",
                        labelSize200First > labelSize100);
                assertTrue("Letter size should grow after config change to 2.0x",
                        letterSize200First > letterSize100);

                // Calling onConfigurationChanged repeatedly must not double-scale.
                view.onConfigurationChanged();
                assertEquals(labelSize200First, view.newLabelPaint(null).getTextSize(), 0.0f);
                assertEquals(letterSize200First, view.getKeyDrawParams().mLetterSize);

                // Changing back to 1.0x must restore exact original sizes.
                updatedConf.fontScale = 1.0f;
                viewRes.updateConfiguration(updatedConf, ctx100.getResources().getDisplayMetrics());
                view.onConfigurationChanged();
                assertEquals(labelSize100, view.newLabelPaint(null).getTextSize(), 0.0f);
                assertEquals(letterSize100, view.getKeyDrawParams().mLetterSize);
            }
        });
    }

    public void testKeyPreviewScalesAndFitsWithoutStaleCacheOrClipping() throws Throwable {
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                final Context ctx100 = createThemedContext(1.0f);
                final Context ctx200 = createThemedContext(2.0f);
                final Keyboard kbd100 = buildKeyboard(ctx100, "en_US", "qwerty",
                        InputType.TYPE_CLASS_TEXT, KeyboardId.ELEMENT_ALPHABET,
                        TEST_KEYBOARD_WIDTH, TEST_KEYBOARD_HEIGHT, false, false);

                final MainKeyboardView view100 = new MainKeyboardView(ctx100, null);
                view100.setKeyboard(kbd100);
                final MainKeyboardView view200 = new MainKeyboardView(ctx200, null);
                view200.setKeyboard(kbd100);

                Key wideKey = null;
                for (final Key key : kbd100.getSortedKeys()) {
                    if ("w".equalsIgnoreCase(key.getLabel())) {
                        wideKey = key;
                        break;
                    }
                }
                assertNotNull("Expected 'w' key in QWERTY layout", wideKey);

                final int previewHeight = ctx100.getResources()
                        .getDimensionPixelSize(R.dimen.config_key_preview_height_lxx);
                final KeyPreviewView preview = new KeyPreviewView(ctx100, null);
                preview.setBackgroundResource(R.drawable.keyboard_key_feedback_background);

                preview.setPreviewVisual(wideKey, kbd100.mIconsSet, view100.getKeyDrawParams(),
                        previewHeight, Color.TRANSPARENT);
                final float textSize100 = preview.getTextSize();

                // Do NOT call clearTextCache() manually: verify KeyPreviewView self-invalidates
                // cache.
                preview.setPreviewVisual(wideKey, kbd100.mIconsSet, view200.getKeyDrawParams(),
                        previewHeight, Color.TRANSPARENT);
                final float textSize200 = preview.getTextSize();
                assertTrue("Key preview text size should scale up at 2.0x",
                        textSize200 > textSize100);

                // Verify vertical and horizontal bounds inside preview background.
                final Drawable bg = preview.getBackground();
                final Rect bgPadding = new Rect();
                bg.getPadding(bgPadding);
                final int maxHeight = previewHeight - bgPadding.top - bgPadding.bottom;
                final int maxWidth = bg.getIntrinsicWidth() - bgPadding.left - bgPadding.right;
                final Paint.FontMetrics fm = preview.getPaint().getFontMetrics();
                assertTrue("Preview text height must fit inside visible bubble height",
                        (fm.descent - fm.ascent) <= maxHeight + 1.0f);
                final float measuredWidth = preview.getPaint().measureText(
                        wideKey.getPreviewLabel());
                assertTrue("Preview text width must fit inside visible bubble width",
                        measuredWidth <= maxWidth + 1.0f);
            }
        });
    }

    public void testAllLayoutsAndMoreKeysRenderCleanlyAcrossFontScales() throws Throwable {
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                final float[] scales = { 0.85f, 1.0f, 1.5f, 2.0f };
                for (final float scale : scales) {
                    final Context ctx = createThemedContext(scale);
                    final MainKeyboardView view = new MainKeyboardView(ctx, null);

                    final Keyboard[] keyboards = {
                            buildKeyboard(ctx, "en_US", "qwerty", InputType.TYPE_CLASS_TEXT,
                                    KeyboardId.ELEMENT_ALPHABET, TEST_KEYBOARD_WIDTH,
                                    TEST_KEYBOARD_HEIGHT, true, true),
                            buildKeyboard(ctx, "en_US", "qwerty", InputType.TYPE_CLASS_TEXT,
                                    KeyboardId.ELEMENT_SYMBOLS, TEST_KEYBOARD_WIDTH,
                                    TEST_KEYBOARD_HEIGHT, true, false),
                            buildKeyboard(ctx, "en_US", "qwerty", InputType.TYPE_CLASS_TEXT,
                                    KeyboardId.ELEMENT_SYMBOLS_SHIFTED, TEST_KEYBOARD_WIDTH,
                                    TEST_KEYBOARD_HEIGHT, true, false),
                            buildKeyboard(ctx, "th", "thai", InputType.TYPE_CLASS_TEXT,
                                    KeyboardId.ELEMENT_ALPHABET, TEST_KEYBOARD_WIDTH,
                                    TEST_KEYBOARD_HEIGHT, true, false),
                            buildKeyboard(ctx, "en_US", "qwerty", InputType.TYPE_CLASS_PHONE,
                                    KeyboardId.ELEMENT_PHONE, TEST_KEYBOARD_WIDTH,
                                    TEST_KEYBOARD_HEIGHT, false, false),
                            buildKeyboard(ctx, "en_US", "qwerty", InputType.TYPE_CLASS_NUMBER,
                                    KeyboardId.ELEMENT_NUMBER, TEST_KEYBOARD_WIDTH,
                                    TEST_KEYBOARD_HEIGHT, false, false),
                    };

                    for (final Keyboard keyboard : keyboards) {
                        view.setKeyboard(keyboard);
                        measureLayoutAndDraw(view);
                    }

                    // Test MoreKeysKeyboard + MoreKeysKeyboardView including narrow screen and URL
                    // .com key.
                    final Keyboard urlKeyboard = buildKeyboard(ctx, "en_US", "qwerty",
                            InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI,
                            KeyboardId.ELEMENT_ALPHABET, 480, 400, true, false);
                    view.setKeyboard(urlKeyboard);
                    final View container = LayoutInflater.from(ctx)
                            .inflate(R.layout.more_keys_keyboard, null);
                    final MoreKeysKeyboardView moreKeysView =
                            container.findViewById(R.id.more_keys_keyboard_view);

                    int testedMoreKeysCount = 0;
                    for (final Key key : urlKeyboard.getSortedKeys()) {
                        if (key.getMoreKeys() == null) {
                            continue;
                        }
                        final MoreKeysKeyboard moreKeys = new MoreKeysKeyboard.Builder(
                                ctx, key, urlKeyboard, false, 0, 0, view.newLabelPaint(key))
                                .build();
                        moreKeysView.setKeyboard(moreKeys);
                        measureLayoutAndDraw(moreKeysView);
                        testedMoreKeysCount++;
                    }
                    assertTrue("Should have verified multiple MoreKeysKeyboard popups",
                            testedMoreKeysCount > 0);
                }
            }
        });
    }

    public void testAutoXScaleDrawingDoesNotPoisonReferenceGeometryCache() throws Throwable {
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                final Context ctx = createThemedContext(1.0f);
                final KeyboardView view = new KeyboardView(ctx, null);

                // Use a distinctive text size so the TypefaceUtils cache starts cold for this
                // (textSize, typeface) key.
                final int uncachedTextSize = 173;
                final KeyDrawParams params = new KeyDrawParams();
                params.mTypeface = Typeface.DEFAULT;
                params.mLetterSize = uncachedTextSize;
                params.mLabelSize = uncachedTextSize;
                params.mTextColor = Color.BLACK;
                params.mAnimAlpha = Constants.Color.ALPHA_OPAQUE;

                // Narrow auto-X-scale-only key whose label overflows keyWidth.
                final int autoXScaleOnlyFlag = 0x4000;
                final Key key = new Key("WWWWW", KeyboardIconsSet.ICON_UNDEFINED,
                        Constants.CODE_UNSPECIFIED, null, null, autoXScaleOnlyFlag,
                        Key.BACKGROUND_TYPE_NORMAL, 0, 0, 120, 120, 0, 0, 0, 0);
                assertTrue(key.needsAutoXScale());
                assertFalse(key.needsAutoScale());

                final Paint drawPaint = new Paint();
                drawPaint.setAntiAlias(true);
                final Bitmap bitmap = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888);
                try {
                    view.onDrawKeyTopVisuals(key, new Canvas(bitmap), drawPaint, params);
                } finally {
                    bitmap.recycle();
                }

                assertEquals(1.0f, drawPaint.getTextScaleX(), 0.0f);

                final Paint referencePaint = new Paint();
                referencePaint.setTypeface(Typeface.DEFAULT);
                referencePaint.setTextSize(uncachedTextSize);
                final Rect expectedBounds = new Rect();
                referencePaint.getTextBounds("M", 0, 1, expectedBounds);

                assertEquals((float) expectedBounds.width(),
                        TypefaceUtils.getReferenceCharWidth(referencePaint), 0.0f);
                assertEquals((float) expectedBounds.height(),
                        TypefaceUtils.getReferenceCharHeight(referencePaint), 0.0f);
            }
        });
    }

    private static void measureLayoutAndDraw(final View view) {
        view.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        final int width = view.getMeasuredWidth();
        final int height = view.getMeasuredHeight();
        assertTrue("View width must be positive", width > 0);
        assertTrue("View height must be positive", height > 0);
        view.layout(0, 0, width, height);
        final Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        try {
            final Canvas canvas = new Canvas(bitmap);
            view.draw(canvas);
        } finally {
            bitmap.recycle();
        }
    }
}

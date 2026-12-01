package es.bbot.formdroid;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Build;
import android.util.Base64;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.method.HideReturnsTransformationMethod;
import android.text.method.PasswordTransformationMethod;
import android.text.TextWatcher;
import android.text.Editable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowManager;
import android.view.WindowInsets;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.apache.cordova.CallbackContext;
import org.apache.cordova.CordovaPlugin;
import org.apache.cordova.PluginResult;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Barra de edición Android para formularios Cordova. Se monta en el contenido
 * de la Activity, por lo que queda físicamente encima del teclado al usar
 * adjustResize. La aplicación Web mantiene sus datos y validaciones.
 */
public final class FormDroid extends CordovaPlugin {
    private FrameLayout content;
    private LinearLayout bar;
    private LinearLayout editRow;
    private FrameLayout header;
    private LinearLayout captionRow;
    private ImageView captionIcon;
    private TextView caption;
    private TextView requiredHint;
    private EditText editor;
    private TextView previous;
    private TextView next;
    private ImageButton reveal;
    private TextView error;
    private CallbackContext listener;
    private String fieldId = "";
    private boolean settingValue = false;
    private boolean keyboardSeen = false;
    private boolean hasPrevious = false;
    private boolean hasNext = true;
    private boolean multiline = false;
    private boolean passwordField = false;
    private boolean passwordVisible = false;
    private int imeBottom = 0;
    private JSONObject rules = new JSONObject();
    private JSONObject theme = new JSONObject();

    @Override
    protected void pluginInitialize() {
        cordova.getActivity().runOnUiThread(() -> {
            cordova.getActivity().getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            content = cordova.getActivity().findViewById(android.R.id.content);
            installInsetsObserver();
            installKeyboardObserver();
        });
    }

    @Override
    public boolean execute(String action, JSONArray args, CallbackContext callback) throws JSONException {
        JSONObject payload = args.optJSONObject(0);
        if ("configure".equals(action)) {
            theme = payload != null ? payload.optJSONObject("theme") : new JSONObject();
            if (theme == null) theme = new JSONObject();
            cordova.getActivity().runOnUiThread(() -> {
                if (bar != null) applyTheme();
                callback.success();
            });
            return true;
        }
        if ("show".equals(action)) {
            final JSONObject field = payload == null ? new JSONObject() : payload;
            cordova.getActivity().runOnUiThread(() -> {
                ensureBar();
                showField(field);
                callback.success();
            });
            return true;
        }
        if ("state".equals(action)) {
            final JSONObject state = payload == null ? new JSONObject() : payload;
            cordova.getActivity().runOnUiThread(() -> {
                if (bar != null && fieldId.equals(state.optString("id", ""))) {
                    presentValidation(state.optBoolean("valid", false), state.optString("message", ""));
                }
                callback.success();
            });
            return true;
        }
        if ("hide".equals(action)) {
            cordova.getActivity().runOnUiThread(() -> {
                hideBar(false);
                callback.success();
            });
            return true;
        }
        if ("listen".equals(action)) {
            listener = callback;
            PluginResult result = new PluginResult(PluginResult.Status.NO_RESULT);
            result.setKeepCallback(true);
            callback.sendPluginResult(result);
            return true;
        }
        return false;
    }

    private void ensureBar() {
        if (bar != null || content == null) return;
        int pad = dp(12);
        bar = new LinearLayout(cordova.getActivity());
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setPadding(pad, dp(8), pad, dp(8));
        bar.setElevation(dp(12));

        header = new FrameLayout(cordova.getActivity());
        LinearLayout.LayoutParams headerParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        headerParams.setMargins(0, 0, 0, dp(7));
        bar.addView(header, headerParams);

        requiredHint = new TextView(cordova.getActivity());
        requiredHint.setText("* campo obligatorio");
        requiredHint.setTextSize(12);
        requiredHint.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        requiredHint.setVisibility(View.INVISIBLE);
        FrameLayout.LayoutParams requiredParams = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END | Gravity.CENTER_VERTICAL);
        requiredParams.setMargins(0, 0, dp(46), 0);
        header.addView(requiredHint, requiredParams);

        captionRow = new LinearLayout(cordova.getActivity());
        captionRow.setGravity(Gravity.CENTER_VERTICAL);
        captionRow.setOrientation(LinearLayout.HORIZONTAL);
        FrameLayout.LayoutParams captionRowParams = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL);
        captionRowParams.setMargins(dp(46), 0, 0, 0);
        header.addView(captionRow, captionRowParams);

        captionIcon = new ImageView(cordova.getActivity());
        captionIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        captionIcon.setVisibility(View.GONE);
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(22), dp(22));
        iconParams.setMargins(0, 0, dp(7), 0);
        captionRow.addView(captionIcon, iconParams);

        caption = new TextView(cordova.getActivity());
        caption.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        caption.setTextSize(16);
        captionRow.addView(caption, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        editRow = new LinearLayout(cordova.getActivity());
        editRow.setGravity(Gravity.CENTER_VERTICAL);
        editRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
        rowParams.topMargin = dp(4);
        bar.addView(editRow, rowParams);

        previous = navigationButton("‹", "Campo anterior");
        next = navigationButton("›", "Campo siguiente");
        editor = new EditText(cordova.getActivity());
        editor.setSingleLine(true);
        editor.setTextSize(18);
        editor.setPadding(dp(12), 0, dp(12), 0);
        editor.setSelectAllOnFocus(false);
        editor.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (!settingValue) {
                    emit("input", fieldId, s.toString());
                    validateEditor();
                }
            }
            @Override public void afterTextChanged(Editable s) { }
        });
        editor.setOnKeyListener((view, keyCode, event) -> {
            if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (keyCode == KeyEvent.KEYCODE_TAB) {
                if (event.isShiftPressed()) {
                    if (hasPrevious) emit("previous", fieldId, "");
                } else if (hasNext && next.isEnabled()) {
                    emit("next", fieldId, "");
                }
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_ENTER && (!multiline || event.isShiftPressed()) && hasNext && next.isEnabled()) {
                emit("next", fieldId, "");
                return true;
            }
            return false;
        });
        editor.setOnEditorActionListener((view, actionId, event) -> {
            if (!multiline && (actionId == EditorInfo.IME_ACTION_NEXT || actionId == EditorInfo.IME_ACTION_DONE)
                    && hasNext && next.isEnabled()) {
                emit("next", fieldId, "");
                return true;
            }
            return false;
        });
        editRow.addView(previous, new LinearLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams editorParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        editorParams.setMargins(dp(6), 0, dp(6), 0);
        editRow.addView(editor, editorParams);
        reveal = new ImageButton(cordova.getActivity());
        reveal.setImageResource(android.R.drawable.ic_menu_view);
        reveal.setBackgroundColor(Color.TRANSPARENT);
        reveal.setContentDescription("Mostrar contraseña");
        reveal.setOnClickListener(view -> togglePassword());
        editRow.addView(reveal, new LinearLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.MATCH_PARENT));
        editRow.addView(next, new LinearLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.MATCH_PARENT));

        error = new TextView(cordova.getActivity());
        error.setTextSize(12);
        error.setPadding(0, dp(4), 0, 0);
        error.setMinHeight(dp(20));
        error.setVisibility(View.INVISIBLE);
        LinearLayout.LayoutParams errorParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        errorParams.setMargins(dp(46), 0, dp(46), 0);
        bar.addView(error, errorParams);

        previous.setOnClickListener(view -> emit("previous", fieldId, ""));
        next.setOnClickListener(view -> emit("next", fieldId, ""));
        applyTheme();
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        params.setMargins(dp(8), 0, dp(8), dp(6));
        content.addView(bar, params);
        bar.setTranslationY(-imeBottom);
        bar.setVisibility(View.GONE);
    }

    private TextView navigationButton(String text, String description) {
        TextView button = new TextView(cordova.getActivity());
        button.setText(text);
        button.setTextSize(32);
        button.setGravity(Gravity.CENTER);
        button.setContentDescription(description);
        button.setClickable(true);
        button.setFocusable(true);
        return button;
    }

    private void showField(JSONObject field) {
        JSONObject design = field.optJSONObject("design");
        if (design != null) {
            theme = design;
            applyTheme();
        }
        fieldId = field.optString("id", "");
        boolean required = field.optBoolean("required", false);
        requiredHint.setVisibility(View.GONE);
        FrameLayout.LayoutParams captionParams = (FrameLayout.LayoutParams) captionRow.getLayoutParams();
        captionParams.setMargins(dp(46), 0, 0, 0);
        captionRow.setLayoutParams(captionParams);
        caption.setText(field.optString("label", "Campo"));
        caption.setTextSize(Math.max(12, theme.optInt("labelSize", 16)));
        editor.setTextSize(Math.max(14, theme.optInt("fieldSize", 18)));
        setCaptionIcon(field.optString("labelIcon", ""), field.optInt("labelIconSize", 16));
        String type = field.optString("type", "text");
        multiline = "textarea".equals(type);
        passwordField = "password".equals(type);
        passwordVisible = false;
        reveal.setVisibility(passwordField ? View.VISIBLE : View.GONE);
        int maxLines = Math.max(1, field.optInt("maxLines", multiline ? 3 : 1));
        LinearLayout.LayoutParams rowParams = (LinearLayout.LayoutParams) editRow.getLayoutParams();
        rowParams.height = dp(multiline ? 20 + Math.min(maxLines, 5) * 24 : 52);
        editRow.setLayoutParams(rowParams);
        editor.setSingleLine(!multiline);
        editor.setMaxLines(maxLines);
        editor.setGravity(multiline ? (Gravity.TOP | Gravity.START) : Gravity.CENTER_VERTICAL);
        rules = field.optJSONObject("rules");
        if (rules == null) rules = new JSONObject();
        int maxLength = field.optInt("maxLength", rules.optInt("maxLength", 255));
        editor.setFilters(maxLength > 0
                ? new InputFilter[]{new InputFilter.LengthFilter(maxLength), maxLinesFilter(maxLines)}
                : new InputFilter[]{maxLinesFilter(maxLines)});
        editor.setInputType(inputType(type));
        editor.setTransformationMethod(passwordField ? PasswordTransformationMethod.getInstance() : null);
        boolean editable = "text".equals(type) || "tel".equals(type) || "email".equals(type) || "number".equals(type) || "password".equals(type) || "textarea".equals(type);
        editor.setEnabled(editable);
        settingValue = true;
        editor.setText(field.optString("value", ""));
        editor.setSelection(editor.length());
        settingValue = false;
        hasPrevious = field.optBoolean("previous", true);
        hasNext = field.optBoolean("next", true);
        editor.setImeOptions(multiline ? EditorInfo.IME_ACTION_NONE : (hasNext ? EditorInfo.IME_ACTION_NEXT : EditorInfo.IME_ACTION_DONE));
        previous.setEnabled(hasPrevious);
        previous.setAlpha(hasPrevious ? 1f : .25f);
        validateEditor();
        boolean opening = bar.getVisibility() != View.VISIBLE;
        if (opening) {
            keyboardSeen = false;
            bar.animate().cancel();
            bar.setTranslationY(0);
        }
        bar.setVisibility(View.VISIBLE);
        if (editable) {
            editor.requestFocus();
            ((InputMethodManager) cordova.getActivity().getSystemService(Context.INPUT_METHOD_SERVICE)).showSoftInput(editor, InputMethodManager.SHOW_IMPLICIT);
        }
    }

    private void setCaptionIcon(String source, int requestedSize) {
        int size = Math.max(16, Math.min(32, requestedSize));
        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) captionIcon.getLayoutParams();
        params.width = dp(size);
        params.height = dp(size);
        captionIcon.setLayoutParams(params);
        captionIcon.setImageDrawable(null);
        captionIcon.setVisibility(View.GONE);
        captionIcon.setTag(source);
        if (source == null || source.isEmpty()) return;
        if (source.startsWith("data:image/")) {
            int comma = source.indexOf(',');
            if (comma > 0) {
                try {
                    byte[] bytes = Base64.decode(source.substring(comma + 1), Base64.DEFAULT);
                    captionIcon.setImageBitmap(BitmapFactory.decodeByteArray(bytes, 0, bytes.length));
                    captionIcon.setVisibility(View.VISIBLE);
                } catch (IllegalArgumentException ignored) { }
            }
            return;
        }
        final String requested = source;
        cordova.getThreadPool().execute(() -> {
            try (java.io.InputStream stream = new java.net.URL(requested).openStream()) {
                final Bitmap bitmap = BitmapFactory.decodeStream(stream);
                cordova.getActivity().runOnUiThread(() -> {
                    if (requested.equals(captionIcon.getTag()) && bitmap != null) {
                        captionIcon.setImageBitmap(bitmap);
                        captionIcon.setVisibility(View.VISIBLE);
                    }
                });
            } catch (Exception ignored) { }
        });
    }

    private InputFilter maxLinesFilter(final int maxLines) {
        return (source, start, end, dest, dstart, dend) -> {
            String candidate = dest.subSequence(0, dstart).toString()
                    + source.subSequence(start, end) + dest.subSequence(dend, dest.length());
            int lines = 1;
            for (int index = 0; index < candidate.length(); index++) if (candidate.charAt(index) == '\n') lines++;
            return lines <= maxLines ? null : "";
        };
    }

    private void togglePassword() {
        if (!passwordField) return;
        int cursor = editor.getSelectionStart();
        passwordVisible = !passwordVisible;
        editor.setTransformationMethod(passwordVisible ? HideReturnsTransformationMethod.getInstance() : PasswordTransformationMethod.getInstance());
        reveal.setAlpha(passwordVisible ? 1f : .55f);
        reveal.setContentDescription(passwordVisible ? "Ocultar contraseña" : "Mostrar contraseña");
        editor.setSelection(Math.max(0, cursor));
    }

    private int inputType(String type) {
        if ("tel".equals(type)) return InputType.TYPE_CLASS_PHONE;
        if ("email".equals(type)) return InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS;
        if ("number".equals(type)) return InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL;
        if ("password".equals(type)) return InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
        if ("textarea".equals(type)) return InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE;
        return InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES;
    }


    private void validateEditor() {
        String value = editor.getText().toString().trim();
        String message = "";
        if (rules.optBoolean("required", false) && value.isEmpty()) message = rules.optString("requiredMessage", "Completa este campo.");
        else if (rules.optInt("minLength", 0) > 0 && value.length() < rules.optInt("minLength")) message = rules.optString("lengthMessage", "El valor es demasiado corto.");
        else if (rules.optInt("maxLength", 0) > 0 && value.length() > rules.optInt("maxLength")) message = rules.optString("lengthMessage", "El valor es demasiado largo.");
        else if (!value.isEmpty() && rules.optBoolean("email", false) && !android.util.Patterns.EMAIL_ADDRESS.matcher(value).matches()) message = rules.optString("formatMessage", "Introduce un correo válido.");
        else if (!value.isEmpty() && rules.optBoolean("phone", false) && !value.replaceAll("\\D", "").matches("[0-9]{8,15}")) message = rules.optString("formatMessage", "Introduce un teléfono válido.");
        else if (!value.isEmpty() && rules.optString("pattern", "").length() > 0) {
            try {
                if (!value.matches(rules.optString("pattern"))) message = rules.optString("formatMessage", "El formato no es válido.");
            } catch (Exception ignored) { }
        }
        presentValidation(message.isEmpty(), message);
    }

    private void presentValidation(boolean valid, String message) {
        if (error == null) return;
        error.setText(message);
        error.setVisibility(message.isEmpty() ? View.INVISIBLE : View.VISIBLE);
        editor.setBackground(rounded(color("field", "#382e27"), valid ? color("accent", "#e7bd4d") : color("error", "#ff6b6b"), 10, valid ? 1 : 2));
        next.setEnabled(hasNext && valid);
        next.setAlpha(!hasNext ? .25f : (valid ? 1f : .35f));
        emitValidation(valid, message);
    }

    private void emitValidation(boolean valid, String message) {
        if (listener == null) return;
        try {
            JSONObject event = new JSONObject();
            event.put("type", "validation");
            event.put("id", fieldId);
            event.put("valid", valid);
            event.put("message", message);
            PluginResult result = new PluginResult(PluginResult.Status.OK, event);
            result.setKeepCallback(true);
            listener.sendPluginResult(result);
        } catch (JSONException ignored) { }
    }

    private void hideBar(boolean fromKeyboard) {
        if (bar == null || bar.getVisibility() != View.VISIBLE) return;
        bar.setVisibility(View.GONE);
        if (!fromKeyboard) {
            ((InputMethodManager) cordova.getActivity().getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(editor.getWindowToken(), 0);
        }
        emit("hide", fieldId, "");
    }


    private void installInsetsObserver() {
        if (content == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return;
        content.setOnApplyWindowInsetsListener((view, insets) -> {
            imeBottom = insets.getInsets(WindowInsets.Type.ime()).bottom;
            return insets;
        });
        content.requestApplyInsets();
    }

    private void installKeyboardObserver() {
        final View root = content != null ? content.getRootView() : cordova.getActivity().getWindow().getDecorView();
        root.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
            @Override public void onGlobalLayout() {
                if (bar == null || bar.getVisibility() != View.VISIBLE) return;
                Rect visible = new Rect();
                root.getWindowVisibleDisplayFrame(visible);
                int keyboardHeight = root.getRootView().getHeight() - visible.bottom;
                if (keyboardHeight >= dp(120)) {
                    emitLayout(keyboardHeight);
                    if (!keyboardSeen) {
                        keyboardSeen = true;
                        bar.animate()
                                .translationY(-keyboardHeight)
                                .setDuration(180)
                                .setInterpolator(new DecelerateInterpolator())
                                .start();
                    } else if (Math.abs(bar.getTranslationY() + keyboardHeight) > dp(4)) {
                        bar.animate()
                                .translationY(-keyboardHeight)
                                .setDuration(90)
                                .setInterpolator(new DecelerateInterpolator())
                                .start();
                    }
                } else if (keyboardSeen) hideBar(true);
            }
        });
    }

    private void applyTheme() {
        int background = color("background", "#211a16");
        int accent = color("accent", "#e7bd4d");
        int text = color("text", "#ffffff");
        GradientDrawable panel = rounded(background, accent, Math.max(8, theme.optInt("radius", 14)), 2);
        bar.setBackground(panel);
        caption.setTextColor(text);
        requiredHint.setTextColor(color("muted", "#bac8d9"));
        editor.setTextColor(text);
        editor.setHintTextColor(color("muted", "#bac8d9"));
        error.setTextColor(color("error", "#ff6b6b"));
        editor.setBackground(rounded(color("field", "#382e27"), accent, 10, 1));
        previous.setTextColor(accent);
        next.setTextColor(accent);
        reveal.setColorFilter(accent);
        reveal.setAlpha(passwordVisible ? 1f : .55f);
    }

    private GradientDrawable rounded(int fill, int stroke, int radius, int width) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(radius));
        shape.setStroke(dp(width), stroke);
        return shape;
    }

    private int color(String key, String fallback) {
        try { return Color.parseColor(theme.optString(key, fallback)); }
        catch (IllegalArgumentException error) { return Color.parseColor(fallback); }
    }

    private void emitLayout(int keyboardHeight) {
        if (listener == null || bar == null) return;
        try {
            JSONObject event = new JSONObject();
            event.put("type", "layout");
            event.put("cardHeight", bar.getHeight());
            event.put("keyboardHeight", keyboardHeight);
            PluginResult result = new PluginResult(PluginResult.Status.OK, event);
            result.setKeepCallback(true);
            listener.sendPluginResult(result);
        } catch (JSONException ignored) { }
    }

    private void emit(String type, String id, String value) {
        if (listener == null) return;
        try {
            JSONObject event = new JSONObject();
            event.put("type", type);
            event.put("id", id);
            event.put("value", value);
            PluginResult result = new PluginResult(PluginResult.Status.OK, event);
            result.setKeepCallback(true);
            listener.sendPluginResult(result);
        } catch (JSONException ignored) { }
    }

    private int dp(int value) {
        return Math.round(value * cordova.getActivity().getResources().getDisplayMetrics().density);
    }
}

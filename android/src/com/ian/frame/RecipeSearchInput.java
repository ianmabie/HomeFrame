package com.ian.frame;

import android.content.Context;
import android.view.KeyEvent;
import android.view.inputmethod.*;
import android.widget.EditText;

/** IME edits are real input; programmatic text/model refreshes are not. */
final class RecipeSearchInput extends EditText {
    private final Runnable input;
    RecipeSearchInput(Context context, Runnable input) { super(context); this.input = input; }
    public boolean onKeyPreIme(int keyCode, KeyEvent event) {
        input.run();
        if (keyCode == KeyEvent.KEYCODE_BACK && event.getAction() == KeyEvent.ACTION_UP) clearFocus();
        return super.onKeyPreIme(keyCode, event);
    }
    public boolean onTextContextMenuItem(int id) {
        input.run(); return super.onTextContextMenuItem(id);
    }
    public InputConnection onCreateInputConnection(EditorInfo info) {
        InputConnection connection = super.onCreateInputConnection(info);
        if (connection == null) return null;
        return new InputConnectionWrapper(connection, false) {
            public boolean commitText(CharSequence text, int position) { input.run(); return super.commitText(text, position); }
            public boolean setComposingText(CharSequence text, int position) { input.run(); return super.setComposingText(text, position); }
            public boolean deleteSurroundingText(int before, int after) { input.run(); return super.deleteSurroundingText(before, after); }
            public boolean sendKeyEvent(KeyEvent event) { input.run(); return super.sendKeyEvent(event); }
            public boolean performEditorAction(int action) { input.run(); return super.performEditorAction(action); }
        };
    }
}

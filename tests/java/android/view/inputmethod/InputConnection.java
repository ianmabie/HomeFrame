package android.view.inputmethod;
/** Observable API 23 IME operations exercised by the production wrapper. */
public interface InputConnection {
 boolean commitText(CharSequence text,int position);boolean setComposingText(CharSequence text,int position);boolean deleteSurroundingText(int before,int after);boolean sendKeyEvent(android.view.KeyEvent event);boolean performEditorAction(int action);
}

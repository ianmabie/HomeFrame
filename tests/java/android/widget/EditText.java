package android.widget;public class EditText extends TextView {
 public static android.view.inputmethod.InputConnection connection;
 public boolean onKeyPreIme(int k,android.view.KeyEvent e){return false;}public boolean onTextContextMenuItem(int id){return true;}public void setImeOptions(int n){}public void setOnEditorActionListener(TextView.OnEditorActionListener l){}
 public EditText(android.content.Context c){super(c);}public void addTextChangedListener(android.text.TextWatcher w){}public android.view.inputmethod.InputConnection onCreateInputConnection(android.view.inputmethod.EditorInfo e){return connection;}
}
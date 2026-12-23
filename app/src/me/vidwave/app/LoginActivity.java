package me.vidwave.app;

import android.app.Activity;
import android.os.AsyncTask;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

public class LoginActivity extends Activity {
    private EditText userInput;
    private EditText passInput;
    private Button signInButton;
    private TextView errorText;

    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.init(this);
        setContentView(R.layout.login);
        LogoLoader.load(this);

        userInput = (EditText) findViewById(R.id.user);
        passInput = (EditText) findViewById(R.id.pass);
        signInButton = (Button) findViewById(R.id.signInButton);
        errorText = (TextView) findViewById(R.id.errorText);

        signInButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                doLogin();
            }
        });
    }

    private void doLogin() {
        final String user = userInput.getText().toString().trim();
        final String pass = passInput.getText().toString();
        if (user.length() == 0 || pass.length() == 0) {
            errorText.setText("Enter your user name and app password.");
            return;
        }
        errorText.setText("");
        signInButton.setEnabled(false);
        signInButton.setText("Signing in...");
        new AsyncTask<Void, Void, String>() {
            private ApiException error;

            protected String doInBackground(Void... params) {
                try {
                    return Api.login(user, pass);
                } catch (ApiException e) {
                    error = e;
                    return null;
                }
            }

            protected void onPostExecute(String token) {
                if (isFinishing()) return;
                signInButton.setEnabled(true);
                signInButton.setText(R.string.sign_in);
                if (token != null) {
                    Prefs.saveLogin(LoginActivity.this, user, token);
                    Toast.makeText(LoginActivity.this, "Signed in as " + user, Toast.LENGTH_SHORT).show();
                    setResult(RESULT_OK);
                    finish();
                } else {
                    errorText.setText(error != null ? error.getMessage() : "Sign-in failed.");
                }
            }
        }.execute();
    }
}

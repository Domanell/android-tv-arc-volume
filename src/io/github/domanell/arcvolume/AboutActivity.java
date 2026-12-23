package io.github.domanell.arcvolume;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** App information and an optional link to support its development. */
public class AboutActivity extends Activity {
    private static final String SOURCE_URL = "https://github.com/Domanell/android-tv-arc-volume";
    private static final String SUPPORT_URL = "https://ko-fi.com/domanell";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout column = Ui.screen(this);
        Ui.add(column, Ui.title(this, "About ARC Volume"), 0);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.HORIZONTAL);
        Ui.add(column, content, Ui.BLOCK);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams infoSize = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f);
        infoSize.rightMargin = Ui.dp(this, 32);
        content.addView(info, infoSize);

        Ui.add(info, Ui.bodyMuted(this, "ARC Volume displays the current volume of a soundbar or "
                + "receiver connected over HDMI ARC/eARC in an on-screen overlay. You can "
                + "customize its position and appearance and optionally show a progress bar."), 0);
        Ui.add(info, Ui.heading(this, "GitHub repository"), Ui.BLOCK);
        TextView source = Ui.link(this, SOURCE_URL, v -> openLink(SOURCE_URL));
        addLink(info, source);

        LinearLayout support = new LinearLayout(this);
        support.setOrientation(LinearLayout.VERTICAL);
        content.addView(support, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f));
        Ui.add(support, Ui.heading(this, "Support the developer"), 0);
        Ui.add(support, Ui.bodyMuted(this, "If you find ARC Volume useful, you can support its "
                + "development. All features remain free."), Ui.SECTION);
        Ui.add(support, Ui.bodyMuted(this, "Scan the QR code with your phone:"), Ui.SECTION);

        ImageView code = new ImageView(this);
        // The build generates no R class, so the drawable is looked up by name.
        code.setImageResource(getResources().getIdentifier("qr_support", "drawable", getPackageName()));
        code.setContentDescription("QR code for ko-fi.com/domanell");
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(Ui.dp(this, 232),
                Ui.dp(this, 232));
        size.topMargin = Ui.dp(this, Ui.GAP);
        size.gravity = Gravity.START;
        support.addView(code, size);
        TextView donate = Ui.link(this, SUPPORT_URL, v -> openLink(SUPPORT_URL));
        addLink(support, donate);

        source.setNextFocusRightId(donate.getId());
        donate.setNextFocusLeftId(source.getId());
        // Nothing is focused at first, so no link looks pre-selected; the first D-pad press
        // focuses one.
        column.setFocusable(true);
        column.setOnKeyListener((v, keyCode, event) -> {
            if (keyCode != KeyEvent.KEYCODE_DPAD_DOWN && keyCode != KeyEvent.KEYCODE_DPAD_UP
                    && keyCode != KeyEvent.KEYCODE_DPAD_LEFT && keyCode != KeyEvent.KEYCODE_DPAD_RIGHT) {
                return false;
            }
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ? donate : source).requestFocus();
            }
            return true;
        });
        column.requestFocus();
    }

    private void addLink(LinearLayout column, TextView link) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = Ui.dp(this, 4);
        column.addView(link, params);
    }

    private void openLink(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, "No app can open this link on the TV.", Toast.LENGTH_LONG).show();
        }
    }
}

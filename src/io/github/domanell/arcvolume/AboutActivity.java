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

/** App information, links to the website and source, and an optional link to support development. */
public class AboutActivity extends Activity {
    private static final String WEBSITE = "domanell.github.io/android-tv-arc-volume";
    private static final String SOURCE = "github.com/Domanell/android-tv-arc-volume";
    private static final String SUPPORT = "ko-fi.com/domanell";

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
        Ui.add(info, Ui.heading(this, "Website"), Ui.BLOCK);
        Ui.add(info, Ui.bodyMuted(this, "Latest version and answers to common questions:"),
                Ui.GAP);
        addCode(info, "qr_website", 132, WEBSITE);
        TextView website = Ui.link(this, WEBSITE, v -> openLink(WEBSITE));
        addLink(info, website);
        Ui.add(info, Ui.heading(this, "GitHub repository"), Ui.SECTION);
        TextView source = Ui.link(this, SOURCE, v -> openLink(SOURCE));
        addLink(info, source);

        LinearLayout support = new LinearLayout(this);
        support.setOrientation(LinearLayout.VERTICAL);
        content.addView(support, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f));
        Ui.add(support, Ui.heading(this, "Support the developer"), 0);
        Ui.add(support, Ui.bodyMuted(this, "If you find ARC Volume useful, you can support its "
                + "development. All features remain free."), Ui.SECTION);
        Ui.add(support, Ui.bodyMuted(this, "Scan the QR code with your phone:"), Ui.SECTION);
        addCode(support, "qr_support", 232, SUPPORT);
        TextView donate = Ui.link(this, SUPPORT, v -> openLink(SUPPORT));
        addLink(support, donate);

        website.setNextFocusRightId(donate.getId());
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
                (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ? donate : website).requestFocus();
            }
            return true;
        });
        column.requestFocus();
    }

    /** Adds a QR code; {@code sizeDp} equals the image size in pixels, so modules stay sharp. */
    private void addCode(LinearLayout column, String drawable, int sizeDp, String address) {
        ImageView code = new ImageView(this);
        // The build generates no R class, so the drawable is looked up by name.
        code.setImageResource(getResources().getIdentifier(drawable, "drawable", getPackageName()));
        code.setContentDescription("QR code for " + address);
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(Ui.dp(this, sizeDp),
                Ui.dp(this, sizeDp));
        size.topMargin = Ui.dp(this, Ui.GAP);
        size.gravity = Gravity.START;
        column.addView(code, size);
    }

    private void addLink(LinearLayout column, TextView link) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = Ui.dp(this, 4);
        column.addView(link, params);
    }

    private void openLink(String address) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://" + address)));
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, "No app can open this link on the TV.", Toast.LENGTH_LONG).show();
        }
    }
}

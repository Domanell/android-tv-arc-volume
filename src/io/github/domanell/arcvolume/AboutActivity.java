package io.github.domanell.arcvolume;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Version and update button, links to the website and source, and an optional link to support
 * development. Many TVs have no browser, so the website and the support page also have QR codes
 * for a phone.
 */
public class AboutActivity extends Activity {
    private static final String WEBSITE = "domanell.github.io/android-tv-arc-volume";
    private static final String SOURCE = "github.com/Domanell/android-tv-arc-volume";
    private static final String SUPPORT = "ko-fi.com/domanell";

    /** Size of the support QR code in dp; its card is exactly as wide as the code and padding. */
    private static final int SUPPORT_CODE = 232;

    /** Space in dp above the website and the source code, twice the space inside a group. */
    private static final int TOPIC_GAP = 32;

    private UpdateButton updateButton;
    private TextView website;
    private TextView source;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout column = Ui.screen(this);
        Ui.add(column, Ui.title(this, "About ARC Volume"), 0);

        LinearLayout content = new LinearLayout(this);
        Ui.add(column, content, Ui.SECTION);
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        // Centers the button on the line of the card's heading.
        info.setPadding(0, Ui.dp(this, 12), 0, 0);
        LinearLayout.LayoutParams infoSize = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        infoSize.rightMargin = Ui.dp(this, Ui.BLOCK);
        content.addView(info, infoSize);
        addInfo(info);

        LinearLayout support = Ui.card(this);
        content.addView(support, new LinearLayout.LayoutParams(
                Ui.dp(this, SUPPORT_CODE + 2 * Ui.BLOCK),
                ViewGroup.LayoutParams.WRAP_CONTENT));
        Ui.add(support, Ui.heading(this, "Support the developer"), 0);
        Ui.add(support, Ui.bodyMuted(this, "If you find ARC Volume useful, you can support its "
                + "development. All features remain free."), 4);
        Ui.add(support, Ui.bodyMuted(this, "Scan the QR code with your phone:"), Ui.GAP);
        support.addView(code("qr_support", SUPPORT), codeSize(SUPPORT_CODE, Ui.GAP));
        TextView donate = Ui.link(this, SUPPORT, v -> openLink(SUPPORT));
        addLink(support, donate);

        // Up and Down stay in the left column; Left and Right move between it and the card.
        website.setNextFocusDownId(source.getId());
        source.setNextFocusUpId(website.getId());
        updateButton.view.setNextFocusRightId(donate.getId());
        website.setNextFocusRightId(donate.getId());
        source.setNextFocusRightId(donate.getId());
        donate.setNextFocusLeftId(source.getId());
        donate.setNextFocusUpId(donate.getId());
        donate.setNextFocusDownId(donate.getId());

        updateButton.view.requestFocus();
    }

    private void addInfo(LinearLayout info) {
        LinearLayout version = new LinearLayout(this);
        version.setGravity(Gravity.CENTER_VERTICAL);
        updateButton = new UpdateButton(this);
        version.addView(updateButton.view);
        TextView number = Ui.body(this, "Version " + MainActivity.versionName(this));
        number.setPadding(Ui.dp(this, 16), 0, 0, 0);
        version.addView(number);
        Ui.add(info, version, 0);
        Ui.add(info, Ui.bodyMuted(this, "ARC Volume displays the current volume of a soundbar or "
                + "receiver connected over HDMI ARC/eARC in an on-screen overlay."), Ui.SECTION);

        LinearLayout help = new LinearLayout(this);
        help.setGravity(Gravity.CENTER_VERTICAL);
        help.addView(code("qr_website", WEBSITE), codeSize(132, 0));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textsSize = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        textsSize.leftMargin = Ui.dp(this, 16);
        help.addView(texts, textsSize);
        Ui.add(texts, Ui.heading(this, "Website"), 0);
        Ui.add(texts, Ui.bodyMuted(this, "Help and common questions"), 4);
        website = Ui.link(this, WEBSITE.replace("/", "/\n"), v -> openLink(WEBSITE));
        addLink(texts, website);
        Ui.add(info, help, TOPIC_GAP);

        Ui.add(info, Ui.heading(this, "Source code"), TOPIC_GAP);
        source = Ui.link(this, SOURCE, v -> openLink(SOURCE));
        addLink(info, source);
    }

    /** Runs on start and again on return from a settings screen. */
    @Override
    protected void onResume() {
        super.onResume();
        updateButton.onResume();
    }

    @Override
    protected void onPause() {
        updateButton.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        updateButton.onDestroy();
        super.onDestroy();
    }

    private ImageView code(String drawable, String address) {
        ImageView code = new ImageView(this);
        // The build generates no R class, so the drawable is looked up by name.
        code.setImageResource(getResources().getIdentifier(drawable, "drawable", getPackageName()));
        code.setContentDescription("QR code for " + address);
        return code;
    }

    /** {@code sizeDp} equals the image size in pixels, so modules stay sharp. */
    private LinearLayout.LayoutParams codeSize(int sizeDp, int topMarginDp) {
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(Ui.dp(this, sizeDp),
                Ui.dp(this, sizeDp));
        size.topMargin = Ui.dp(this, topMarginDp);
        return size;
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

package io.github.domanell.arcvolume;

import android.app.Activity;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.LinearLayout;

/**
 * Shows the debug log as a QR code made by {@link LogShare}. The website page in the code shows the
 * log on the phone and helps the user send it. A photo of the screen holds the same log. The TV
 * itself sends nothing.
 */
public class ShareLogActivity extends Activity {
    /** {@link LogShare#digits}. */
    static final String EXTRA_DIGITS = "digits";
    /** {@link LogShare#eventCount}. */
    static final String EXTRA_EVENT_COUNT = "eventCount";
    /** App version and TV model, readable on a photo even when the code is not. */
    static final String EXTRA_DEVICE = "device";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setBackgroundColor(Ui.BACKGROUND);
        root.setPadding(Ui.dp(this, 48), Ui.dp(this, 12), Ui.dp(this, 24), Ui.dp(this, 12));
        setContentView(root);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setPadding(0, Ui.dp(this, 15), Ui.dp(this, 32), 0);
        root.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        QrView qr = new QrView(this);
        qr.setCode(QrCode.encode(LogShare.PAGE, getIntent().getStringExtra(EXTRA_DIGITS)));
        qr.setContentDescription("QR code with the debug log");
        root.addView(qr, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));

        Ui.add(left, Ui.title(this, "Share log"), 0);
        int events = getIntent().getIntExtra(EXTRA_EVENT_COUNT, 0);
        if (events == 0) {
            Ui.add(left, Ui.body(this, "No volume events were recorded. Go back, repeat the problem "
                    + "with the volume buttons and select Share log again."), Ui.SECTION);
        }
        Ui.add(left, Ui.body(this, "Scan the code with your phone. The page that opens shows the "
                + "log and helps you send it."), Ui.SECTION);
        Ui.add(left, Ui.body(this, "If the code does not scan, take a photo of it and attach it to "
                + "a report on GitHub. Let the code fill the frame."), Ui.SECTION);
        Ui.add(left, Ui.bodyMuted(this, "The code holds the State page"
                + (events == 0 ? "" : events == 1 ? " and 1 event" : " and the last " + events
                        + " events") + ". The TV does not send anything."), Ui.BLOCK);
        Ui.add(left, Ui.bodyMuted(this, getIntent().getStringExtra(EXTRA_DEVICE)), Ui.SECTION);
    }
}

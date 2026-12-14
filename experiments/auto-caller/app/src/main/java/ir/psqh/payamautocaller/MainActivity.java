package ir.psqh.payamautocaller;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;

public class MainActivity extends Activity {
    private static final int REQUEST_CALL = 41;
    private static final int REQUEST_AUDIO = 42;

    private EditText phoneInput;
    private TextView fileLabel;
    private TextView statusLabel;
    private Button playButton;
    private Uri audioUri;
    private MediaPlayer player;
    private AudioManager audioManager;
    private boolean previousSpeakerState;
    private boolean speakerChanged;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
        buildScreen();
    }

    private void buildScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22), dp(28), dp(22), dp(22));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setGravity(Gravity.TOP);
        root.setBackgroundColor(0xFFF7F8FA);

        TextView title = text("Payam Auto Caller", 25, true);
        root.addView(title, matchWrap());

        TextView subtitle = text("تماس با سیم‌کارت و پخش پیام صوتی", 15, false);
        subtitle.setTextColor(0xFF596579);
        root.addView(subtitle, params(0, -2, 0, 8, 0, 24));

        root.addView(text("شماره تلفن", 16, true), matchWrap());
        phoneInput = new EditText(this);
        phoneInput.setSingleLine(true);
        phoneInput.setInputType(3);
        phoneInput.setHint("مثلاً 09123456789");
        phoneInput.setTextDirection(View.TEXT_DIRECTION_LTR);
        root.addView(phoneInput, params(-1, -2, 0, 6, 0, 18));

        Button chooseButton = button("انتخاب فایل صوتی (MP3 / WAV)");
        root.addView(chooseButton, params(-1, -2, 0, 0, 0, 8));
        chooseButton.setOnClickListener(v -> chooseAudio());

        fileLabel = text("هنوز فایلی انتخاب نشده است", 13, false);
        fileLabel.setTextColor(0xFF596579);
        root.addView(fileLabel, params(-1, -2, 0, 0, 0, 22));

        Button callButton = button("تماس با سیم‌کارت");
        root.addView(callButton, params(-1, -2, 0, 0, 0, 10));
        callButton.setOnClickListener(v -> beginCall());

        playButton = button("پخش پیام برای مخاطب");
        playButton.setEnabled(false);
        root.addView(playButton, params(-1, -2, 0, 0, 0, 10));
        playButton.setOnClickListener(v -> playMessage());

        Button stopButton = button("توقف پخش");
        root.addView(stopButton, params(-1, -2, 0, 0, 0, 18));
        stopButton.setOnClickListener(v -> stopMessage());

        statusLabel = text("ابتدا فایل را انتخاب کنید؛ سپس تماس بگیرید.", 14, false);
        statusLabel.setTextColor(0xFF344054);
        root.addView(statusLabel, matchWrap());

        TextView note = text("پس از اینکه مخاطب پاسخ داد، دکمه پخش را بزنید. برای شنیده‌شدن پیام، بلندگوی گوشی روشن می‌شود.", 13, false);
        note.setTextColor(0xFF7A4B00);
        root.addView(note, params(-1, -2, 0, 24, 0, 0));

        setContentView(root);
    }

    private void chooseAudio() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("audio/*");
        startActivityForResult(intent, REQUEST_AUDIO);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_AUDIO && resultCode == RESULT_OK && data != null && data.getData() != null) {
            audioUri = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(audioUri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (SecurityException ignored) {
                // Some document providers issue a temporary rather than persistable grant.
            }
            String name = audioUri.getLastPathSegment();
            fileLabel.setText("فایل انتخاب‌شده: " + (name == null ? "فایل صوتی" : name));
            playButton.setEnabled(true);
            statusLabel.setText("فایل آماده است. شماره را وارد و تماس را برقرار کنید.");
        }
    }

    private void beginCall() {
        String number = phoneInput.getText().toString().trim();
        if (number.isEmpty()) {
            phoneInput.setError("شماره تلفن را وارد کنید");
            return;
        }
        if (audioUri == null) {
            statusLabel.setText("ابتدا یک فایل صوتی انتخاب کنید.");
            return;
        }
        if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CALL_PHONE}, REQUEST_CALL);
            return;
        }
        launchCall(number);
    }

    private void launchCall(String number) {
        try {
            Intent call = new Intent(Intent.ACTION_CALL, Uri.fromParts("tel", number, null));
            startActivity(call);
            statusLabel.setText("تماس آغاز شد. پس از پاسخ مخاطب، «پخش پیام» را بزنید.");
        } catch (SecurityException e) {
            statusLabel.setText("مجوز تماس داده نشد.");
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQUEST_CALL && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            launchCall(phoneInput.getText().toString().trim());
        } else if (requestCode == REQUEST_CALL) {
            statusLabel.setText("برای تماس، مجوز برقراری تماس لازم است.");
        }
    }

    private void playMessage() {
        if (audioUri == null) return;
        stopMessage();
        previousSpeakerState = audioManager.isSpeakerphoneOn();
        try {
            // Public Android API: use the phone speaker during the active call.
            // The handset microphone may carry this sound to the other party;
            // this is device/firmware dependent and is not guaranteed.
            audioManager.setSpeakerphoneOn(true);
            speakerChanged = true;

            player = new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build());
            player.setDataSource(this, audioUri);
            player.setOnPreparedListener(mp -> {
                mp.start();
                statusLabel.setText("پیام در حال پخش است...");
            });
            player.setOnCompletionListener(mp -> {
                statusLabel.setText("پخش پیام تمام شد.");
                stopMessage();
            });
            player.setOnErrorListener((mp, what, extra) -> {
                statusLabel.setText("پخش فایل ناموفق بود. فرمت فایل را بررسی کنید.");
                stopMessage();
                return true;
            });
            player.prepareAsync();
        } catch (IOException | IllegalStateException e) {
            statusLabel.setText("خطا در بازکردن فایل صوتی: " + e.getMessage());
            stopMessage();
        }
    }

    private void stopMessage() {
        if (player != null) {
            try { if (player.isPlaying()) player.stop(); } catch (IllegalStateException ignored) {}
            player.release();
            player = null;
        }
        if (speakerChanged && audioManager != null) {
            audioManager.setSpeakerphoneOn(previousSpeakerState);
            speakerChanged = false;
        }
    }

    @Override
    protected void onDestroy() {
        stopMessage();
        super.onDestroy();
    }

    private TextView text(String value, int size, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(0xFF172033);
        if (bold) t.setTypeface(null, 1);
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }

    private Button button(String value) {
        Button b = new Button(this);
        b.setText(value);
        b.setAllCaps(false);
        return b;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams params(int w, int h, int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(dp(left), dp(top), dp(right), dp(bottom));
        return p;
    }
}

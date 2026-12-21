package com.icity.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;

public class LicenseActivity extends NavActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_license);
        installPopBack();
        Glass.tintAccentTree(this, findViewById(android.R.id.content));
        findViewById(R.id.license_root).setBackground(Glass.page(this));

        findViewById(R.id.license_back).setOnClickListener(v -> NavTransitions.pop(this));

        TextView source = findViewById(R.id.license_source);
        source.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://github.com/Kyant0/AndroidLiquidGlass")));
            } catch (Exception ignored) {
            }
        });

        TextView text = findViewById(R.id.license_text);
        text.setText(readRawText());
    }

    private String readRawText() {
        StringBuilder sb = new StringBuilder();
        InputStream is = getResources().openRawResource(R.raw.apache_license);
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, "UTF-8"))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append('\n');
            }
        } catch (Exception e) {
            sb.append("Apache License 2.0\nhttp://www.apache.org/licenses/");
        }
        return sb.toString();
    }
}

package com.icity.app;

import android.app.Activity;
import android.os.Bundle;

/** 应用介绍页：这是什么、能做什么、数据怎么放。与「开源许可」拆开成独立入口。 */
public class AppInfoActivity extends NavActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_app_info);
        installPopBack();

        findViewById(R.id.info_root).setBackground(Glass.page(this));
        findViewById(R.id.info_back).setOnClickListener(v -> NavTransitions.pop(this));

        ((android.widget.TextView) findViewById(R.id.info_version))
                .setText("版本 " + Updater.currentVersionName(this) + " · 个人封装版");
    }
}

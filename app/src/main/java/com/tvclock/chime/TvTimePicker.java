package com.tvclock.chime;

import android.app.Dialog;
import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 遥控器友好的时间选择对话框：左边选小时，右边选分钟。
 */
public class TvTimePicker extends Dialog {

    private static final int[] MINUTE_STEPS = {0, 5, 10, 15, 20, 25, 30, 35, 40, 45, 50, 55};

    public interface OnTimePicked {
        void onPicked(int hour, int minute);
    }

    private final OnTimePicked callback;
    private final String titleText;
    private int hour;
    private int minute;
    private ListView hourList;
    private ListView minuteList;

    public TvTimePicker(Context context, int hour, int minute, String title, OnTimePicked callback) {
        super(context, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
        this.hour = ((hour % 24) + 24) % 24;
        this.minute = ((minute % 1440) + 1440) % 1440;
        this.callback = callback;
        this.titleText = title;
        setTitle(title);
        setContentView(buildView());
    }

    private View buildView() {
        Context context = getContext();
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(28), dp(20), dp(28), dp(20));

        TextView title = new TextView(context);
        title.setText(titleText);
        title.setTextColor(0xFFECEFF3);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        LinearLayout columns = new LinearLayout(context);
        columns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams columnsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        columns.setLayoutParams(columnsLp);

        List<String> hours = new ArrayList<>();
        for (int i = 0; i < 24; i++) {
            hours.add(String.format(Locale.CHINA, "%02d 时", i));
        }
        hourList = new ListView(context);
        hourList.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        hourList.setAdapter(new ArrayAdapter<String>(context, R.layout.item_time, R.id.tvTime, hours));
        hourList.setSelection(hour);
        hourList.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                hour = position;
                minuteList.requestFocus();
            }
        });
        columns.addView(hourList);

        List<String> minutes = new ArrayList<>();
        for (int step : MINUTE_STEPS) {
            minutes.add(String.format(Locale.CHINA, "%02d 分", step));
        }
        minuteList = new ListView(context);
        minuteList.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        minuteList.setAdapter(new ArrayAdapter<String>(context, R.layout.item_time, R.id.tvTime, minutes));
        minuteList.setSelection(indexOfMinute(minute));
        minuteList.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                minute = MINUTE_STEPS[position];
                confirm();
            }
        });
        columns.addView(minuteList);

        root.addView(columns);

        LinearLayout buttons = new LinearLayout(context);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.END);
        LinearLayout.LayoutParams buttonsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        buttons.setLayoutParams(buttonsLp);

        Button cancel = new Button(context);
        cancel.setText("取消");
        cancel.setAllCaps(false);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismiss();
            }
        });
        buttons.addView(cancel);

        Button ok = new Button(context);
        ok.setText("确定");
        ok.setAllCaps(false);
        ok.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int h = hourList.getSelectedItemPosition();
                int m = minuteList.getSelectedItemPosition();
                if (h >= 0) {
                    hour = h;
                }
                if (m >= 0) {
                    minute = MINUTE_STEPS[m];
                }
                confirm();
            }
        });
        buttons.addView(ok);
        root.addView(buttons);

        return root;
    }

    private void confirm() {
        if (callback != null) {
            callback.onPicked(hour, minute);
        }
        dismiss();
    }

    @Override
    public void onStart() {
        super.onStart();
        if (getWindow() != null) {
            getWindow().setLayout(dp(760), dp(600));
            getWindow().setGravity(Gravity.CENTER);
        }
        hourList.requestFocus();
    }

    private static int indexOfMinute(int minute) {
        int best = 0;
        for (int i = 0; i < MINUTE_STEPS.length; i++) {
            if (minute >= MINUTE_STEPS[i]) {
                best = i;
            }
        }
        return best;
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                getContext().getResources().getDisplayMetrics());
    }
}

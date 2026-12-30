package dev.kcw.camera;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.view.*;
import android.widget.*;
import java.util.function.IntConsumer;
import static android.view.ViewGroup.LayoutParams.*;

final class ShootingSheet extends Dialog {
    private final Finder ui;
    private final LinearLayout list;
    private final ColorStateList colors;

    ShootingSheet(Finder ui) {
        super(ui.getContext());
        this.ui = ui;
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window window = getWindow();
        window.setGravity(Gravity.BOTTOM);
        window.setBackgroundDrawable(ui.round(ui.body(),22));
        ScrollView scroll = new ScrollView(getContext());
        list = new LinearLayout(getContext());
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(ui.dp(22),ui.dp(12),ui.dp(22),ui.dp(14));
        scroll.addView(list);
        setContentView(scroll);
        setCanceledOnTouchOutside(true);
        window.setLayout(Math.min(ui.getWidth(),ui.dp(460)),WRAP_CONTENT);
        colors = new ColorStateList(new int[][]{{android.R.attr.state_checked},{}},
                new int[]{ui.accent(),ui.filmMode ? 0xffa4a09e : 0xff8b9297});
        LinearLayout header = new LinearLayout(getContext());
        TextView name = ui.label("촬영 설정",19);
        name.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        name.setTextColor(ui.ink());
        header.addView(name,new LinearLayout.LayoutParams(0,MATCH_PARENT,1));
        TextView done = ui.label("완료",15);
        done.setTextColor(ui.accent());
        done.setOnClickListener(v -> dismiss());
        header.addView(done,ui.dp(56),MATCH_PARENT);
        list.addView(header,MATCH_PARENT,ui.dp(52));
    }

    Switch toggle(String name,boolean checked) {
        Switch row = new Switch(getContext());
        row.setText(name);
        row.setTextSize(15);
        row.setTextColor(ui.ink());
        row.setMinHeight(ui.dp(49));
        row.setThumbTintList(colors);
        row.setTrackTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked},{}},
                new int[]{(ui.accent() & 0xffffff) | 0x66000000,ui.filmMode ? 0x49ffffff : 0x39000000}));
        row.setChecked(checked);
        list.addView(row,MATCH_PARENT,WRAP_CONTENT);
        return row;
    }

    void timer(int value, IntConsumer select) {
        RadioGroup line = new RadioGroup(getContext());
        line.setOrientation(LinearLayout.HORIZONTAL);
        TextView name = ui.label("타이머",15);
        name.setTextColor(ui.ink());
        name.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        line.addView(name,ui.dp(62),MATCH_PARENT);
        for (int seconds : new int[]{0,3,5,10}) {
            RadioButton option = new RadioButton(getContext());
            option.setId(View.generateViewId());
            option.setText(seconds==0 ? "끔" : seconds+"초");
            option.setTextSize(14);
            option.setGravity(Gravity.CENTER);
            option.setButtonDrawable(null);
            option.setPadding(0,0,0,0);
            option.setOnCheckedChangeListener((button,checked) -> {
                button.setTextColor(checked ? ui.body() : ui.ink());
                button.setBackground(checked ? ui.round(ui.accent(),12) : null);
                if (checked) select.accept(seconds);
            });
            option.setTextColor(ui.ink());
            line.addView(option,new RadioGroup.LayoutParams(0,MATCH_PARENT,1));
            if (seconds==value) line.check(option.getId());
        }
        list.addView(line,MATCH_PARENT,ui.dp(48));
    }

    void action(String name,Runnable run) {
        TextView row = ui.label(name,15);
        row.setTextColor(ui.accent());
        row.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        row.setOnClickListener(v -> { dismiss(); run.run(); });
        list.addView(row,MATCH_PARENT,ui.dp(50));
    }
}

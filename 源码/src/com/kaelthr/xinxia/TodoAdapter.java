package com.kaelthr.xinxia;

import android.content.Context;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class TodoAdapter extends BaseAdapter {
    private final Context context;
    private final List<NotificationStore.Item> items = new ArrayList<>();
    private final LayoutInflater inflater;
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm", Locale.getDefault());
    private final SimpleDateFormat dateFmt = new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault());

    public TodoAdapter(Context context) {
        this.context = context;
        this.inflater = LayoutInflater.from(context);
    }

    public void setItems(List<NotificationStore.Item> newItems) {
        items.clear();
        items.addAll(newItems);
        notifyDataSetChanged();
    }

    @Override
    public int getCount() {
        return items.size();
    }

    @Override
    public Object getItem(int position) {
        return items.get(position);
    }

    @Override
    public long getItemId(int position) {
        return items.get(position).id;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        View v = convertView != null ? convertView : inflater.inflate(R.layout.item_todo, parent, false);
        NotificationStore.Item it = items.get(position);
        ImageView check = v.findViewById(R.id.todo_check);
        TextView title = v.findViewById(R.id.todo_title);
        TextView text = v.findViewById(R.id.todo_text);
        TextView meta = v.findViewById(R.id.todo_meta);

        check.setImageResource(it.todoDone ? R.drawable.ic_todo_on : R.drawable.ic_todo_off);
        String label = TextUtils.isEmpty(it.label) ? it.pkg : it.label;
        title.setText(TextUtils.isEmpty(it.title) ? label : it.title);
        title.setTextColor(context.getColor(it.todoDone ? R.color.muted : R.color.text));
        int flags = title.getPaintFlags();
        if (it.todoDone) {
            title.setPaintFlags(flags | Paint.STRIKE_THRU_TEXT_FLAG);
        } else {
            title.setPaintFlags(flags & ~Paint.STRIKE_THRU_TEXT_FLAG);
        }
        title.setTypeface(null, it.todoDone ? Typeface.NORMAL : Typeface.BOLD);
        text.setText(it.text);
        text.setTextColor(context.getColor(it.todoDone ? R.color.muted : R.color.snippet));
        String category = TextUtils.isEmpty(it.category) ? "" : " · " + it.category;
        meta.setText(label + " · " + formatTime(it.postTime) + category + (it.todoDone ? " · 已完成" : ""));
        return v;
    }

    private String formatTime(long ms) {
        Calendar now = Calendar.getInstance();
        Calendar t = Calendar.getInstance();
        t.setTimeInMillis(ms);
        if (now.get(Calendar.YEAR) == t.get(Calendar.YEAR)
                && now.get(Calendar.DAY_OF_YEAR) == t.get(Calendar.DAY_OF_YEAR)) {
            return timeFmt.format(new Date(ms));
        }
        return dateFmt.format(new Date(ms));
    }
}

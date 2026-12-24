package com.kaelthr.xinxia;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class NotificationAdapter extends BaseAdapter {
    private final Context context;
    private final List<NotificationStore.Item> items = new ArrayList<>();
    private final Map<String, Drawable> iconCache = new HashMap<>();
    private final LayoutInflater inflater;
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm", Locale.getDefault());
    private final SimpleDateFormat dateFmt = new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault());
    private boolean selectionMode = false;
    private final Set<Long> selectedIds = new HashSet<>();

    public NotificationAdapter(Context context) {
        this.context = context;
        this.inflater = LayoutInflater.from(context);
    }

    public void setItems(List<NotificationStore.Item> newItems) {
        items.clear();
        items.addAll(newItems);
        notifyDataSetChanged();
    }

    public void setSelectionMode(boolean mode) {
        if (selectionMode != mode) {
            selectionMode = mode;
            notifyDataSetChanged();
        }
    }

    public void setSelectedIds(Set<Long> ids) {
        selectedIds.clear();
        if (ids != null) {
            selectedIds.addAll(ids);
        }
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
        View v = convertView != null ? convertView : inflater.inflate(R.layout.item_notification, parent, false);
        NotificationStore.Item it = items.get(position);
        boolean selected = selectionMode && selectedIds.contains(it.id);
        if (selectionMode) {
            v.setBackgroundResource(selected ? R.drawable.bg_card_unread : R.drawable.bg_card);
        } else {
            v.setBackgroundResource(it.read ? R.drawable.bg_card : R.drawable.bg_card_unread);
        }

        ImageView icon = v.findViewById(R.id.item_icon);
        View dot = v.findViewById(R.id.item_dot);
        TextView title = v.findViewById(R.id.item_title);
        TextView text = v.findViewById(R.id.item_text);
        TextView meta = v.findViewById(R.id.item_meta);
        TextView pin = v.findViewById(R.id.item_pin);

        if (selectionMode) {
            icon.setImageResource(selected ? R.drawable.ic_todo_on : R.drawable.ic_todo_off);
        } else {
            Drawable d = iconCache.get(it.pkg);
            if (d == null) {
                try {
                    d = context.getPackageManager().getApplicationIcon(it.pkg);
                } catch (Exception e) {
                    d = context.getDrawable(android.R.drawable.ic_dialog_info);
                }
                if (d != null) {
                    iconCache.put(it.pkg, d);
                }
            }
            icon.setImageDrawable(d);
        }

        String label = TextUtils.isEmpty(it.label) ? it.pkg : it.label;
        title.setText(TextUtils.isEmpty(it.title) ? label : it.title);
        title.setTypeface(null, it.read ? Typeface.NORMAL : Typeface.BOLD);
        title.setTextColor(context.getColor(it.read ? R.color.muted : R.color.text));
        text.setText(it.text);
        text.setTextColor(context.getColor(it.read ? R.color.muted : R.color.snippet));
        String category = TextUtils.isEmpty(it.category) ? "" : " · " + it.category;
        meta.setText(label + " · " + formatTime(it.postTime) + category);
        dot.setVisibility(it.read ? View.GONE : View.VISIBLE);
        pin.setVisibility(it.pinned ? View.VISIBLE : View.GONE);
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

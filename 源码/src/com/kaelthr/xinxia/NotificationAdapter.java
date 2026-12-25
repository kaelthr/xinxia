package com.kaelthr.xinxia;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.TextUtils;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.view.LayoutInflater;
import android.view.MotionEvent;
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
    private String searchQuery = "";
    private final Set<Long> selectedIds = new HashSet<>();
    private OnSelectionCircleListener selectionCircleListener;

    public interface OnSelectionCircleListener {
        void onSelectionCircle(NotificationStore.Item item);
    }

    public void setOnSelectionCircleListener(OnSelectionCircleListener listener) {
        selectionCircleListener = listener;
    }

    public NotificationAdapter(Context context) {
        this.context = context;
        this.inflater = LayoutInflater.from(context);
    }

    public void setItems(List<NotificationStore.Item> newItems) {
        items.clear();
        items.addAll(newItems);
        notifyDataSetChanged();
    }

    public void setSearchQuery(String query) {
        searchQuery = query == null ? "" : query.trim();
    }

    private CharSequence highlight(String text) {
        if (TextUtils.isEmpty(searchQuery) || TextUtils.isEmpty(text)) {
            return text;
        }
        String lower = text.toLowerCase(Locale.getDefault());
        String query = searchQuery.toLowerCase(Locale.getDefault());
        SpannableString sp = new SpannableString(text);
        int start = 0;
        while (true) {
            int index = lower.indexOf(query, start);
            if (index < 0) {
                break;
            }
            int end = index + query.length();
            sp.setSpan(new BackgroundColorSpan(0x332C7B63), index, end,
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            sp.setSpan(new ForegroundColorSpan(context.getColor(R.color.text)), index, end,
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            start = end;
        }
        return sp;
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
        boolean groupHeader = !it.child && it.groupCount > 1;
        boolean groupAllSelected = false;
        if (groupHeader) {
            if (it.groupMemberIds != null && it.groupMemberIds.length > 0) {
                groupAllSelected = true;
                for (long memberId : it.groupMemberIds) {
                    if (!selectedIds.contains(memberId)) {
                        groupAllSelected = false;
                        break;
                    }
                }
            } else {
                groupAllSelected = it.groupAllSelected;
            }
        }
        boolean selected = selectionMode
                && (groupHeader ? groupAllSelected : selectedIds.contains(it.id));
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
        ImageView selectAll = v.findViewById(R.id.item_select_all);

        if (selectionMode && groupHeader) {
            selectAll.setVisibility(View.VISIBLE);
            selectAll.setImageResource(groupAllSelected
                    ? R.drawable.ic_todo_on : R.drawable.ic_todo_off);
            selectAll.setOnTouchListener(new View.OnTouchListener() {
                @Override
                public boolean onTouch(View v, MotionEvent event) {
                    if (event.getAction() == MotionEvent.ACTION_UP
                            && selectionCircleListener != null) {
                        selectionCircleListener.onSelectionCircle(it);
                    }
                    return true;
                }
            });
        } else {
            selectAll.setVisibility(View.GONE);
            selectAll.setOnTouchListener(null);
        }

        if (selectionMode && !groupHeader) {
            icon.setImageResource(selected ? R.drawable.ic_todo_on : R.drawable.ic_todo_off);
            icon.setClickable(true);
            icon.setOnTouchListener(new View.OnTouchListener() {
                @Override
                public boolean onTouch(View v, MotionEvent event) {
                    if (event.getAction() == MotionEvent.ACTION_UP
                            && selectionCircleListener != null) {
                        selectionCircleListener.onSelectionCircle(it);
                    }
                    return true;
                }
            });
        } else {
            icon.setOnTouchListener(null);
            icon.setClickable(false);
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
        String titleText = TextUtils.isEmpty(it.title) ? label : it.title;
        if (it.child) {
            titleText = "↳ " + titleText;
        } else if (it.groupCount > 1) {
            titleText = titleText + " · " + it.groupCount + " 条" + (it.expanded ? " ▾" : " ▸");
        }
        title.setText(highlight(titleText));
        text.setVisibility(groupHeader && it.expanded ? View.GONE : View.VISIBLE);
        v.setTranslationX(0f);
        float density = context.getResources().getDisplayMetrics().density;
        int side = Math.round(14 * density);
        int top = Math.round(13 * density);
        int indent = it.child ? Math.round(14 * density) : 0;
        v.setPadding(side + indent, top, side, top);
        v.setAlpha(it.child ? 0.94f : 1f);
        title.setTypeface(null, it.read ? Typeface.NORMAL : Typeface.BOLD);
        title.setTextColor(context.getColor(it.read ? R.color.muted : R.color.text));
        String displayText = it.text == null ? "" : it.text;
        String displayCategory = it.category;
        long displayTime = it.postTime;
        if (groupHeader && !it.expanded) {
            if (it.groupPreviewText != null) {
                displayText = it.groupPreviewText;
            }
            if (it.groupPreviewCategory != null) {
                displayCategory = it.groupPreviewCategory;
            }
            if (it.groupPreviewTime > 0) {
                displayTime = it.groupPreviewTime;
            }
        }
        text.setText(highlight(displayText));
        text.setTextColor(context.getColor(it.read ? R.color.muted : R.color.snippet));
        String category = TextUtils.isEmpty(displayCategory) ? "" : " · " + displayCategory;
        meta.setText(label + " · " + formatTime(displayTime) + category);
        dot.setVisibility(it.read ? View.GONE : View.VISIBLE);
        boolean showPin = groupHeader ? it.groupPinned : it.pinned;
        pin.setVisibility(showPin && !(groupHeader && it.expanded)
                ? View.VISIBLE : View.GONE);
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

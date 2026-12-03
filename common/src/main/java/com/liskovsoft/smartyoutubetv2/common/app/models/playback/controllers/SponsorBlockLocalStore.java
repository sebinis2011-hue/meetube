package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import android.content.Context;
import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/** Persistent cache for community segments and user-created local segments. */
public final class SponsorBlockLocalStore {
    private static final String PREF_KEY = "sponsorblock_local_segments_v1";
    private static final int MAX_CACHED_VIDEOS = 300;
    private static SponsorBlockLocalStore sInstance;
    private final AppPrefs mPrefs;

    private SponsorBlockLocalStore(Context context) {
        mPrefs = AppPrefs.instance(context.getApplicationContext());
    }

    public static synchronized SponsorBlockLocalStore instance(Context context) {
        if (sInstance == null) sInstance = new SponsorBlockLocalStore(context);
        return sInstance;
    }

    public synchronized List<SponsorSegment> getSegments(String videoId) {
        if (videoId == null) return Collections.emptyList();
        JSONArray entries = readRoot().optJSONArray(videoId);
        if (entries == null) return Collections.emptyList();
        List<SponsorSegment> result = new ArrayList<>();
        for (int i = 0; i < entries.length(); i++) {
            JSONObject item = entries.optJSONObject(i);
            if (item == null) continue;
            LocalSegment segment = parse(item);
            if (segment != null) result.add(segment);
        }
        return result;
    }

    /** Replace only cached community data; personal segments are preserved. */
    public synchronized void saveCommunitySegments(String videoId, List<SponsorSegment> segments) {
        if (videoId == null || segments == null) return;
        JSONObject root = readRoot();
        JSONArray entries = new JSONArray();
        JSONArray previous = root.optJSONArray(videoId);
        if (previous != null) {
            for (int i = 0; i < previous.length(); i++) {
                JSONObject item = previous.optJSONObject(i);
                if (item != null && item.optBoolean("personal", false)) entries.put(item);
            }
        }
        for (SponsorSegment segment : segments) {
            if (isValid(segment)) entries.put(toJson(segment, false));
        }
        putValue(root, videoId, entries);
        trimOldest(root);
        writeRoot(root);
    }

    /** Save a user-defined segment locally. Times are milliseconds. */
    public synchronized boolean addPersonalSegment(String videoId, long startMs, long endMs,
                                                    String category, String action) {
        if (videoId == null || category == null || category.trim().isEmpty()
                || startMs < 0 || endMs <= startMs) return false;
        JSONObject root = readRoot();
        JSONArray entries = root.optJSONArray(videoId);
        if (entries == null) entries = new JSONArray();
        entries.put(toJson(new LocalSegment(startMs, endMs, category, action), true));
        putValue(root, videoId, entries);
        trimOldest(root);
        writeRoot(root);
        return true;
    }

    public synchronized int removePersonalSegments(String videoId) {
        if (videoId == null) return 0;
        JSONObject root = readRoot();
        JSONArray previous = root.optJSONArray(videoId);
        if (previous == null) return 0;
        JSONArray kept = new JSONArray();
        int removed = 0;
        for (int i = 0; i < previous.length(); i++) {
            JSONObject item = previous.optJSONObject(i);
            if (item == null) continue;
            if (item.optBoolean("personal", false)) removed++;
            else kept.put(item);
        }
        putValue(root, videoId, kept);
        writeRoot(root);
        return removed;
    }

    private JSONObject readRoot() {
        String raw = mPrefs.getProfileData(PREF_KEY);
        if (raw == null || raw.isEmpty()) return new JSONObject();
        try { return new JSONObject(raw); }
        catch (JSONException error) { return new JSONObject(); }
    }

    private void writeRoot(JSONObject root) {
        mPrefs.setProfileData(PREF_KEY, root.toString());
    }

    private void putValue(JSONObject root, String key, JSONArray value) {
        try { root.put(key, value); }
        catch (JSONException ignored) { }
    }

    private void trimOldest(JSONObject root) {
        if (root.length() <= MAX_CACHED_VIDEOS) return;
        Iterator<String> keys = root.keys();
        while (root.length() > MAX_CACHED_VIDEOS && keys.hasNext()) root.remove(keys.next());
    }

    private boolean isValid(SponsorSegment segment) {
        return segment != null && segment.getStartMs() >= 0
                && segment.getEndMs() > segment.getStartMs() && segment.getCategory() != null;
    }

    private JSONObject toJson(SponsorSegment segment, boolean personal) {
        JSONObject item = new JSONObject();
        try {
            item.put("start", segment.getStartMs());
            item.put("end", segment.getEndMs());
            item.put("category", segment.getCategory());
            item.put("action", segment.getAction() == null ? SponsorSegment.ACTION_SKIP : segment.getAction());
            item.put("personal", personal);
        } catch (JSONException ignored) { }
        return item;
    }

    private LocalSegment parse(JSONObject item) {
        long start = item.optLong("start", -1);
        long end = item.optLong("end", -1);
        String category = item.optString("category", null);
        if (start < 0 || end <= start || category == null || category.isEmpty()) return null;
        return new LocalSegment(start, end, category, item.optString("action", SponsorSegment.ACTION_SKIP));
    }

    private static final class LocalSegment implements SponsorSegment {
        private final long mStart;
        private final long mEnd;
        private final String mCategory;
        private final String mAction;
        LocalSegment(long start, long end, String category, String action) {
            mStart = start; mEnd = end; mCategory = category;
            mAction = action == null ? SponsorSegment.ACTION_SKIP : action;
        }
        @Override public long getStartMs() { return mStart; }
        @Override public long getEndMs() { return mEnd; }
        @Override public String getCategory() { return mCategory; }
        @Override public String getAction() { return mAction; }
    }
}

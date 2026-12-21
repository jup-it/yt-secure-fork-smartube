package com.liskovsoft.leanbackassistant.search;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import androidx.annotation.Nullable;

import com.liskovsoft.googlecommon.common.helpers.ServiceHelper;
import com.liskovsoft.leanbackassistant.utils.AppUtil;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.sharedutils.mylogger.Log;

public class SearchableActivity extends Activity {
    private static final String TAG = "SearchableActivity";

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Intent incoming = getIntent();
        Uri uri = incoming != null ? incoming.getData() : null;
        if (incoming != null && Intent.ACTION_VIEW.equals(incoming.getAction()) && uri != null
                && "content".equals(uri.getScheme()) && getString(com.liskovsoft.leanbackassistant.R.string.search_authority).equals(uri.getAuthority())
                && uri.getPathSegments().size() == 2 && "video".equals(uri.getPathSegments().get(0))) {
            try {
                int id = Integer.parseInt(uri.getPathSegments().get(1));
                Intent intent = AppUtil.getInstance(this).createAppIntent(obtainVideoOrChannelUrl(id));
                if (intent != null) startActivity(intent);
            } catch (NumberFormatException e) {
                Log.d(TAG, "Invalid search result ID");
            }
        }

        finish();
    }

    private String obtainVideoOrChannelUrl(int id) {
        MediaItem video = VideoContentProvider.findVideoWithId(id);

        if (video != null) {
            return video.getVideoId() != null ? ServiceHelper.videoIdToFullUrl(video.getVideoId()) : ServiceHelper.channelIdToFullUrl(video.getChannelId());
        }

        return null;
    }
}

package com.liskovsoft.smartyoutubetv2.tv.launchers;

import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter;

public class ChannelsLauncherActivity extends QuickActionActivity {
    @Override
    protected void openSection() {
        BrowsePresenter.instance(this).selectSection(MediaGroup.TYPE_CHANNEL_UPLOADS);
    }
}

package com.liskovsoft.smartyoutubetv2.tv.launchers;

import com.liskovsoft.smartyoutubetv2.common.app.presenters.SearchPresenter;

public class SearchLauncherActivity extends QuickActionActivity {
    @Override
    protected void openSection() {
        SearchPresenter.instance(this).startSearch(null);
    }
}

package com.liskovsoft.smartyoutubetv2.common.app.presenters.settings;

import android.content.Context;
import android.text.TextUtils;
import androidx.core.content.ContextCompat;
import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SponsorBlockController;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SponsorBlockController.SegmentAction;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionCategory;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.base.BasePresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.prefs.SponsorBlockData;
import com.liskovsoft.smartyoutubetv2.common.utils.AppDialogUtil;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class SponsorBlockSettingsPresenter extends BasePresenter<Void> {
    private final SponsorBlockData mSponsorBlockData;

    public SponsorBlockSettingsPresenter(Context context) {
        super(context);
        mSponsorBlockData = SponsorBlockData.instance(context);
    }

    public static SponsorBlockSettingsPresenter instance(Context context) {
        return new SponsorBlockSettingsPresenter(context);
    }

    public void show(Runnable onFinish) {
        AppDialogPresenter settingsPresenter = AppDialogPresenter.instance(getContext());

        appendSponsorBlockSwitch(settingsPresenter);
        appendExcludeChannelButton(settingsPresenter);
        appendActionsCategory(settingsPresenter);
        appendColorMarkersCategory(settingsPresenter);
        appendIgnoreShortSegmentsCategory(settingsPresenter);
        appendMiscCategory(settingsPresenter);
        appendLocalSegmentTools(settingsPresenter);
        appendLinks(settingsPresenter);

        settingsPresenter.showDialog(getContext().getString(R.string.content_block_provider), onFinish);
    }

    public void show() {
        show(null);
    }

    private void appendSponsorBlockSwitch(AppDialogPresenter settingsPresenter) {
        Video video = null;

        if (getViewManager().getTopView() == PlaybackView.class) {
            video = PlaybackPresenter.instance(getContext()).getVideo();
        }

        final String channelId = video != null ? video.channelId : null;
        boolean isChannelExcluded = mSponsorBlockData.isChannelExcluded(channelId);

        OptionItem sponsorBlockOption = UiOptionItem.from(getContext().getString(R.string.enable),
                option -> {
                    mSponsorBlockData.setSponsorBlockEnabled(option.isSelected());
                    mSponsorBlockData.stopExcludingChannel(channelId);
                },
                !isChannelExcluded && mSponsorBlockData.isSponsorBlockEnabled()
        );

        settingsPresenter.appendSingleSwitch(sponsorBlockOption);
    }

    private void appendActionsCategory(AppDialogPresenter settingsPresenter) {
        List<OptionItem> options = new ArrayList<>();

        Set<SegmentAction> actions = mSponsorBlockData.getActions();

        for (SegmentAction action : actions) {
            options.add(UiOptionItem.from(
                    getColoredString(mSponsorBlockData.getLocalizedRes(action.segmentCategory), mSponsorBlockData.getColorRes(action.segmentCategory)),
                    optionItem -> {
                        AppDialogPresenter dialogPresenter = AppDialogPresenter.instance(getContext());

                        List<OptionItem> nestedOptions = new ArrayList<>();
                        nestedOptions.add(UiOptionItem.from(getContext().getString(R.string.content_block_action_none),
                                optionItem1 -> mSponsorBlockData.setAction(action.segmentCategory, SponsorBlockData.ACTION_DO_NOTHING),
                                action.actionType == SponsorBlockData.ACTION_DO_NOTHING));
                        nestedOptions.add(UiOptionItem.from(getContext().getString(R.string.content_block_action_only_skip),
                                optionItem1 -> mSponsorBlockData.setAction(action.segmentCategory, SponsorBlockData.ACTION_SKIP_ONLY),
                                action.actionType == SponsorBlockData.ACTION_SKIP_ONLY));
                        nestedOptions.add(UiOptionItem.from(getContext().getString(R.string.content_block_action_toast),
                                optionItem1 -> mSponsorBlockData.setAction(action.segmentCategory, SponsorBlockData.ACTION_SKIP_WITH_TOAST),
                                action.actionType == SponsorBlockData.ACTION_SKIP_WITH_TOAST));
                        nestedOptions.add(UiOptionItem.from(getContext().getString(R.string.content_block_action_dialog),
                                optionItem1 -> mSponsorBlockData.setAction(action.segmentCategory, SponsorBlockData.ACTION_SHOW_DIALOG),
                                action.actionType == SponsorBlockData.ACTION_SHOW_DIALOG));

                        String title = getContext().getString(mSponsorBlockData.getLocalizedRes(action.segmentCategory));

                        dialogPresenter.appendRadioCategory(title, nestedOptions);
                        dialogPresenter.showDialog(title);
                    }));
        }

        settingsPresenter.appendStringsCategory(getContext().getString(R.string.content_block_action_type), options);
    }

    private void appendColorMarkersCategory(AppDialogPresenter settingsPresenter) {
        List<OptionItem> options = new ArrayList<>();

        for (String segmentCategory : mSponsorBlockData.getAllCategories()) {
            options.add(UiOptionItem.from(getColoredString(mSponsorBlockData.getLocalizedRes(segmentCategory), mSponsorBlockData.getColorRes(segmentCategory)),
                    optionItem -> {
                        if (optionItem.isSelected()) {
                            mSponsorBlockData.enableColorMarker(segmentCategory);
                        } else {
                            mSponsorBlockData.disableColorMarker(segmentCategory);
                        }
                    },
                    mSponsorBlockData.isColorMarkerEnabled(segmentCategory)));
        }

        settingsPresenter.appendCheckedCategory(getContext().getString(R.string.sponsor_color_markers), options);
    }

    private void appendIgnoreShortSegmentsCategory(AppDialogPresenter settingsPresenter) {
        OptionCategory category = AppDialogUtil.createIgnoreShortSegmentsCategory(getContext());
        settingsPresenter.appendCategory(category);
    }

    private void appendLinks(AppDialogPresenter settingsPresenter) {
        OptionItem statsCheckOption = UiOptionItem.from(getContext().getString(R.string.content_block_status),
                option -> Utils.openLink(getContext(), getContext().getString(R.string.content_block_status_url)));

        OptionItem webSiteOption = UiOptionItem.from(getContext().getString(R.string.about_sponsorblock),
                option -> Utils.openLink(getContext(), getContext().getString(R.string.content_block_provider_url)));

        settingsPresenter.appendSingleButton(statsCheckOption);
        settingsPresenter.appendSingleButton(webSiteOption);
    }

    private void appendMiscCategory(AppDialogPresenter settingsPresenter) {
        List<OptionItem> options = new ArrayList<>();
        
        options.add(UiOptionItem.from(getContext().getString(R.string.paid_content_notification),
                optionItem -> mSponsorBlockData.setPaidContentNotificationEnabled(optionItem.isSelected()),
                mSponsorBlockData.isPaidContentNotificationEnabled()));

        options.add(UiOptionItem.from(getContext().getString(R.string.skip_each_segment_once),
                optionItem -> mSponsorBlockData.setDontSkipSegmentAgainEnabled(optionItem.isSelected()),
                mSponsorBlockData.isDontSkipSegmentAgainEnabled()));


        settingsPresenter.appendCheckedCategory(getContext().getString(R.string.player_other), options);
    }

    private void appendLocalSegmentTools(AppDialogPresenter settingsPresenter) {
        PlaybackPresenter playback = PlaybackPresenter.instance(getContext());
        Video video = playback.getVideo();
        SponsorBlockController controller = playback.getController(SponsorBlockController.class);

        if (video == null || video.videoId == null || controller == null) {
            return;
        }

        settingsPresenter.appendSingleButton(UiOptionItem.from(
                getContext().getString(R.string.sponsorblock_local_mark_start),
                option -> {
                    if (controller.markLocalSegmentStart()) {
                        MessageHelpers.showMessage(getContext(),
                                getContext().getString(R.string.sponsorblock_local_start_marked));
                    }
                }));

        settingsPresenter.appendSingleButton(UiOptionItem.from(
                getContext().getString(R.string.sponsorblock_local_finish),
                option -> {
                    if (!controller.hasPendingLocalSegmentStart()) {
                        MessageHelpers.showMessage(getContext(),
                                getContext().getString(R.string.sponsorblock_local_mark_start_first));
                        return;
                    }

                    List<OptionItem> categories = new ArrayList<>();
                    Set<String> enabledCategories = mSponsorBlockData.getEnabledCategories();
                    for (String category : mSponsorBlockData.getAllCategories()) {
                        if (!enabledCategories.contains(category)) {
                            continue;
                        }
                        Integer titleRes = mSponsorBlockData.getLocalizedRes(category);
                        if (titleRes == null) {
                            continue;
                        }
                        categories.add(UiOptionItem.from(getContext().getString(titleRes),
                                selected -> {
                                    boolean saved = controller.finishLocalSegment(category);
                                    AppDialogPresenter.instance(getContext()).goBack();
                                    MessageHelpers.showMessage(getContext(), getContext().getString(
                                            saved ? R.string.sponsorblock_local_saved : R.string.sponsorblock_local_invalid));
                                }));
                    }

                    if (categories.isEmpty()) {
                        MessageHelpers.showMessage(getContext(),
                                getContext().getString(R.string.sponsorblock_local_enable_category_first));
                        return;
                    }

                    AppDialogPresenter dialog = AppDialogPresenter.instance(getContext());
                    dialog.appendRadioCategory(getContext().getString(R.string.sponsorblock_local_choose_category), categories);
                    dialog.showDialog(getContext().getString(R.string.sponsorblock_local_choose_category));
                }));

        settingsPresenter.appendSingleButton(UiOptionItem.from(
                getContext().getString(R.string.sponsorblock_local_delete),
                option -> {
                    int removed = controller.removeLocalSegments();
                    MessageHelpers.showMessage(getContext(), getContext().getString(
                            R.string.sponsorblock_local_deleted, removed));
                }));
    }

    private void appendExcludeChannelButton(AppDialogPresenter settingsPresenter) {
        Video video = PlaybackPresenter.instance(getContext()).getVideo();

        if (video == null || getViewManager().getTopView() != PlaybackView.class) {
            return;
        }

        settingsPresenter.appendSingleButton(AppDialogUtil.createExcludeFromContentBlockButton(getContext(), video, MediaServiceManager.instance(), settingsPresenter::closeDialog));
    }

    private CharSequence getColoredString(int strResId, int colorResId) {
        String origin = getContext().getString(strResId);
        CharSequence colorMark = Utils.color("●", ContextCompat.getColor(getContext(), colorResId));
        return TextUtils.concat( colorMark, " ", origin);
    }
}

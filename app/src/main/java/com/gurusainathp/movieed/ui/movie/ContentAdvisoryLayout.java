package com.gurusainathp.movieed.ui.movie;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.gurusainathp.movieed.R;

/**
 * Horizontal advisory container that keeps the right-hand certification badge strictly square,
 * sized to match the advisory bar height with clean padding and zero overlap.
 */
public class ContentAdvisoryLayout extends LinearLayout {

    private static final int MIN_BADGE_DP = 44;
    private static final int MAX_BADGE_DP = 60;

    private final int minBadgePx;
    private final int maxBadgePx;

    public ContentAdvisoryLayout(@NonNull Context context) {
        this(context, null);
    }

    public ContentAdvisoryLayout(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public ContentAdvisoryLayout(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        float density = context.getResources().getDisplayMetrics().density;
        minBadgePx = Math.round(MIN_BADGE_DP * density);
        maxBadgePx = Math.round(MAX_BADGE_DP * density);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        View bar = findViewById(R.id.view_advisory_bar);
        View content = findViewById(R.id.layout_advisory_content);
        View badge = findViewById(R.id.tv_details_rating);

        if (bar == null || content == null || badge == null || badge.getVisibility() == View.GONE) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            return;
        }

        int totalWidth = MeasureSpec.getSize(widthMeasureSpec);
        int horizPadding = getPaddingLeft() + getPaddingRight();
        int vertPadding = getPaddingTop() + getPaddingBottom();

        int barWidth = bar.getLayoutParams().width;
        if (barWidth < 0) barWidth = 0;

        MarginLayoutParams contentLp = (MarginLayoutParams) content.getLayoutParams();
        MarginLayoutParams badgeLp = (MarginLayoutParams) badge.getLayoutParams();
        int fixedWidth = horizPadding + barWidth
                + contentLp.leftMargin + contentLp.rightMargin
                + badgeLp.leftMargin + badgeLp.rightMargin;

        int badgeSide = minBadgePx;
        int contentHeight = 0;

        // Pass 1 + optional refinement so text wraps around the exact square badge width.
        for (int pass = 0; pass < 2; pass++) {
            int availContentWidth = Math.max(0, totalWidth - fixedWidth - badgeSide);
            content.measure(
                    MeasureSpec.makeMeasureSpec(availContentWidth, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
            );
            contentHeight = content.getMeasuredHeight();
            int nextSide = Math.max(minBadgePx, Math.min(contentHeight, maxBadgePx));
            if (nextSide == badgeSide) {
                break;
            }
            badgeSide = nextSide;
        }

        int innerHeight = Math.max(contentHeight, badgeSide);

        bar.measure(
                MeasureSpec.makeMeasureSpec(barWidth, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(innerHeight, MeasureSpec.EXACTLY)
        );

        int badgeSpec = MeasureSpec.makeMeasureSpec(badgeSide, MeasureSpec.EXACTLY);
        badge.measure(badgeSpec, badgeSpec);

        // Re-center content vertically within innerHeight if badge is taller than text.
        if (content.getMeasuredHeight() != innerHeight) {
            content.measure(
                    MeasureSpec.makeMeasureSpec(content.getMeasuredWidth(), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(innerHeight, MeasureSpec.EXACTLY)
            );
        }

        setMeasuredDimension(
                resolveSize(totalWidth, widthMeasureSpec),
                resolveSize(innerHeight + vertPadding, heightMeasureSpec)
        );
    }
}

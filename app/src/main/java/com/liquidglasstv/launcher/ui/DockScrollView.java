package com.liquidglasstv.launcher.ui;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.HorizontalScrollView;

/**
 * HorizontalScrollView, который измеряет содержимое без ограничения по ширине экрана.
 * Стоковый HorizontalScrollView измеряет ребёнка с AT_MOST = ширина вью, из-за чего
 * favoritesContainer никогда не становился шире экрана и прокрутка не работала.
 */
public class DockScrollView extends HorizontalScrollView {

    public DockScrollView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int widthMode = MeasureSpec.getMode(widthMeasureSpec);
        int widthSize = MeasureSpec.getSize(widthMeasureSpec);
        int heightMode = MeasureSpec.getMode(heightMeasureSpec);
        int heightSize = MeasureSpec.getSize(heightMeasureSpec);

        View child = getChildAt(0);
        int childW = 0;
        int childH = 0;
        if (child != null && child.getVisibility() != GONE) {
            LayoutParams lp = (LayoutParams) child.getLayoutParams();
            int unconstrained = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
            int childWidthSpec = getChildMeasureSpec(unconstrained,
                    getPaddingLeft() + getPaddingRight(), lp.width);
            int childHeightSpec = getChildMeasureSpec(heightMeasureSpec,
                    getPaddingTop() + getPaddingBottom(), lp.height);
            child.measure(childWidthSpec, childHeightSpec);
            childW = child.getMeasuredWidth();
            childH = child.getMeasuredHeight();
        }

        int w = widthMode == MeasureSpec.UNSPECIFIED
                ? childW + getPaddingLeft() + getPaddingRight() : widthSize;
        int h = heightMode == MeasureSpec.UNSPECIFIED
                ? childH + getPaddingTop() + getPaddingBottom() : heightSize;
        setMeasuredDimension(w, h);
    }
}

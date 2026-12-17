/*
 * This file is a part of Telegram X
 * Copyright © 2014 (tgx-android@pm.me)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package org.thunderdog.challegram.data;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewParent;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.loader.ComplexReceiver;
import org.thunderdog.challegram.loader.Receiver;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.TdlibUi;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.util.DrawableProvider;
import org.thunderdog.challegram.util.text.FormattedText;
import org.thunderdog.challegram.util.text.Text;
import org.thunderdog.challegram.util.text.TextColorSets;
import org.thunderdog.challegram.widget.PageBlockView;

import java.util.ArrayList;

import me.vkryl.core.collection.LongSparseIntArray;
import me.vkryl.core.lambda.Destroyable;
import tgx.td.Td;

public class PageBlockTable extends PageBlock implements Destroyable {
  private static final int MARGIN_BOTTOM = 6;
  private static final int MARGIN_HORIZONTAL = 12;
  private static final int PADDING_HORIZONTAL = 8;
  private static final int PADDING_VERTICAL = 8;
  private static final int BUBBLE_PADDING_VERTICAL = 10;

  private final Cell[] cellsList;
  private final int totalColumnsCount;
  private final int totalRowsCount;

  private float scrollX;
  private int viewportWidth;
  private float touchDownX, touchDownY, lastTouchX;
  private boolean isDraggingHorizontally;
  private boolean touchInterceptDisallowed;
  private Paint bubbleBorderPaint;

  public PageBlockTable (ViewController<?> context, TdApi.PageBlockTable block, int quoteLevel, @Nullable TdlibUi.UrlOpenParameters openParameters) {
    this(context, block, quoteLevel, false, false, openParameters);
  }

  public PageBlockTable (ViewController<?> context, TdApi.PageBlockTable block, int quoteLevel, boolean isRichMessage, boolean isOutgoingBubble, @Nullable TdlibUi.UrlOpenParameters openParameters) {
    super(context, block, quoteLevel);
    setRichMessage(isRichMessage, isOutgoingBubble);

    final LongSparseIntArray keys = new LongSparseIntArray(50);
    final ArrayList<Cell> cellsList = new ArrayList<>();

    int currentIndexY = 0;
    if (block != null && block.cells != null) {
      for (TdApi.PageBlockTableCell[] rowCells : block.cells) {
        if (rowCells == null) {
          continue;
        }
        int currentIndexX = 0;
        for (TdApi.PageBlockTableCell cell : rowCells) {
          if (cell == null) {
            continue;
          }
          while (keys.get(currentIndexX, 0) > 0) {
            currentIndexX += 1;
          }
          int colspan = Math.max(1, cell.colspan);
          int rowspan = Math.max(1, cell.rowspan);
          FormattedText parsedText = cell.text != null ? FormattedText.parseRichText(context, cell.text, openParameters) : null;
          cellsList.add(new Cell(this, cell, currentIndexX, currentIndexY, parsedText));
          for (int x = 0; x < colspan; x++) {
            long key = currentIndexX + x;
            keys.put(key, Math.max(rowspan, keys.get(key, 0)));
          }
          currentIndexX += colspan;
        }
        currentIndexY += 1;
        for (int a = 0; a < keys.size(); a++) {
          keys.setValueAt(a, Math.max(keys.valueAt(a) - 1, 0));
        }
      }
    }

    int columnsCount = 0;
    int rowsCount = 0;

    for (Cell cell : cellsList) {
      columnsCount = Math.max(columnsCount, cell.cellPositionEndX());
      rowsCount = Math.max(rowsCount, cell.cellPositionEndY());
    }

    this.cellsList = cellsList.toArray(new Cell[0]);
    this.totalColumnsCount = columnsCount;
    this.totalRowsCount = rowsCount;
  }

  @Override
  public int getRelatedViewType () {
    return ListItem.TYPE_PAGE_BLOCK_TABLE;
  }

  @Override
  public void requestIcons (ComplexReceiver receiver) {
    int iconCount = 0;
    for (Cell cell : cellsList) {
      if (cell.text != null) {
        cell.text.requestMedia(receiver, iconCount, cell.iconCount);
      }
      iconCount += cell.iconCount;
    }
    receiver.clearReceiversWithHigherKey(iconCount);
  }

  private int tableHeight;
  private int customTableWidth;

  @Override
  protected int computeHeight (View view, final int maxContentWidth) {
    final int horizontalMargin = isRichMessage ? 0 : Screen.dp(MARGIN_HORIZONTAL);
    final int topMargin = getContentTop();
    final int bottomMargin = Screen.dp(MARGIN_BOTTOM);
    final int defaultWidth = Math.max(1, maxContentWidth - horizontalMargin * 2);
    this.viewportWidth = defaultWidth;

    for (Cell cell : cellsList) {
      cell.prepareToBuild(defaultWidth);
    }

    final TableLayout tableLayoutMaxWidth = TableLayout.valueOf(this.cellsList, totalColumnsCount, totalRowsCount, Cell.METRIC_TYPE_MAX);
    final TableLayout tableLayoutMinWidth = TableLayout.valueOf(this.cellsList, totalColumnsCount, totalRowsCount, Cell.METRIC_TYPE_MIN);

    final float[] tableCordsX;
    final float[] tableCordsY;
    if (tableLayoutMaxWidth.tableWidth <= defaultWidth) {
      float diff = defaultWidth - tableLayoutMaxWidth.tableWidth;
      float add = diff / totalColumnsCount;

      final float[] columnsWidth = new float[tableLayoutMaxWidth.columnWidth.length];
      for (int a = 0; a < columnsWidth.length; a++) {
        columnsWidth[a] = tableLayoutMaxWidth.columnWidth[a] + add;
      }

      tableCordsX = TableLayout.computeCordsArray(columnsWidth);
      tableCordsY = tableLayoutMaxWidth.cellsY;
    } else {
      final float[] minColumnsWidth = new float[tableLayoutMaxWidth.columnWidth.length];
      float minTableWidth = 0f;
      final float minFloor = isRichMessage ? Screen.dp(76f) : 0f;
      for (int a = 0; a < minColumnsWidth.length; a++) {
        float w = tableLayoutMinWidth.columnWidth[a];
        if (isRichMessage) {
          w = Math.max(w, Math.min(tableLayoutMaxWidth.columnWidth[a], minFloor));
        }
        minColumnsWidth[a] = w;
        minTableWidth += w;
      }
      if (minTableWidth <= defaultWidth) {
        final float W = defaultWidth - minTableWidth;
        final float D = tableLayoutMaxWidth.tableWidth - minTableWidth;

        final float[] columnsWidth = new float[tableLayoutMaxWidth.columnWidth.length];
        for (int a = 0; a < columnsWidth.length; a++) {
          final float d = tableLayoutMaxWidth.columnWidth[a] - minColumnsWidth[a];
          columnsWidth[a] = D > 0f ? (minColumnsWidth[a] + (d * W / D)) : minColumnsWidth[a];
        }

        tableCordsX = TableLayout.computeCordsArray(columnsWidth);
        for (Cell cell : cellsList) {
          cell.build((int) Math.ceil(tableCordsX[cell.cellPositionEndX()] - tableCordsX[cell.cellPositionStartX()] + 2));
        }
        tableCordsY = TableLayout.computeCordsArrayY(cellsList, totalRowsCount, Cell.METRIC_TYPE_CURRENT);
      } else {
        tableCordsX = TableLayout.computeCordsArray(minColumnsWidth);
        for (Cell cell : cellsList) {
          cell.build((int) Math.ceil(tableCordsX[cell.cellPositionEndX()] - tableCordsX[cell.cellPositionStartX()] + 2));
        }
        tableCordsY = TableLayout.computeCordsArrayY(cellsList, totalRowsCount, Cell.METRIC_TYPE_CURRENT);
      }
    }

    customTableWidth = Math.round(tableCordsX[tableCordsX.length - 1]);
    final int maxScrollX = Math.max(0, customTableWidth - viewportWidth);
    if (scrollX > maxScrollX) {
      scrollX = maxScrollX;
    } else if (scrollX < 0f) {
      scrollX = 0f;
    }

    for (Cell cell : cellsList) {
      cell.bounds.set(
        Math.round(tableCordsX[cell.cellPositionStartX()]),
        Math.round(tableCordsY[cell.cellPositionStartY()]),
        Math.round(tableCordsX[cell.cellPositionEndX()]),
        Math.round(tableCordsY[cell.cellPositionEndY()]));
      cell.bounds.offset(horizontalMargin, topMargin);
      if (cell.text != null && cell.text.hasMedia()) {
        cell.text.notifyMediaChanged(null);
      }
    }

    this.tableHeight = Math.round(tableCordsY[tableCordsY.length - 1]);

    return topMargin + tableHeight + bottomMargin;
  }

  @Override
  public int getCustomWidth () {
    return customTableWidth + (isRichMessage ? 0 : Screen.dp(MARGIN_HORIZONTAL) * 2);
  }

  public boolean canScrollHorizontally () {
    return isRichMessage && customTableWidth > viewportWidth;
  }

  @Override
  public boolean isHorizontalDragActive () {
    return isDraggingHorizontally;
  }

  public float getScrollX () {
    return scrollX;
  }

  private void setDisallowParentIntercept (@Nullable View view, boolean disallow) {
    if (touchInterceptDisallowed == disallow || view == null) {
      return;
    }
    ViewParent parent = view.getParent();
    if (parent != null) {
      parent.requestDisallowInterceptTouchEvent(disallow);
      touchInterceptDisallowed = disallow;
    }
  }

  @Override
  public boolean handleTouchEvent (View view, MotionEvent e) {
    final Text.ClickCallback callback = getClickCallback();
    if (canScrollHorizontally()) {
      switch (e.getActionMasked()) {
        case MotionEvent.ACTION_DOWN: {
          touchDownX = e.getX();
          touchDownY = e.getY();
          lastTouchX = e.getX();
          isDraggingHorizontally = false;
          if (e.getY() >= getContentTop() && e.getY() <= getContentTop() + tableHeight) {
            dispatchTouchToCells(view, e, callback);
            return true;
          }
          break;
        }
        case MotionEvent.ACTION_MOVE: {
          if (!isDraggingHorizontally) {
            float dx = e.getX() - touchDownX;
            float dy = e.getY() - touchDownY;
            if (Math.abs(dx) > Screen.getTouchSlop() && Math.abs(dx) > Math.abs(dy)
                && touchDownY >= getContentTop() && touchDownY <= getContentTop() + tableHeight) {
              isDraggingHorizontally = true;
              setDisallowParentIntercept(view, true);
              MotionEvent cancel = MotionEvent.obtain(e);
              cancel.setAction(MotionEvent.ACTION_CANCEL);
              try {
                dispatchTouchToCells(view, cancel, callback);
              } finally {
                cancel.recycle();
              }
              for (Cell cell : cellsList) {
                if (cell.text != null) {
                  cell.text.cancelTouch();
                }
              }
              lastTouchX = e.getX();
              return true;
            }
          } else {
            float delta = lastTouchX - e.getX();
            lastTouchX = e.getX();
            float maxScrollX = Math.max(0, customTableWidth - viewportWidth);
            float newScrollX = Math.max(0f, Math.min(maxScrollX, scrollX + delta));
            if (newScrollX != scrollX) {
              scrollX = newScrollX;
              if (view != null) {
                view.invalidate();
              }
            }
            return true;
          }
          break;
        }
        case MotionEvent.ACTION_UP:
        case MotionEvent.ACTION_CANCEL: {
          setDisallowParentIntercept(view, false);
          if (isDraggingHorizontally) {
            isDraggingHorizontally = false;
            return true;
          }
          break;
        }
      }
    }
    return dispatchTouchToCells(view, e, callback);
  }

  private boolean dispatchTouchToCells (View view, MotionEvent e, @Nullable Text.ClickCallback callback) {
    boolean handled = false;
    if (scrollX != 0f) {
      e.offsetLocation(scrollX, 0f);
    }
    try {
      for (Cell cell : cellsList) {
        if (cell.text != null && cell.text.onTouchEvent(view, e, callback)) {
          handled = true;
          break;
        }
      }
    } finally {
      if (scrollX != 0f) {
        e.offsetLocation(-scrollX, 0f);
      }
    }
    return handled;
  }

  @Override
  protected int getContentTop () {
    return Screen.dp(Td.isEmpty(((TdApi.PageBlockTable) block).caption) ? 6f : 2f);
  }

  @Override
  protected int getContentHeight () {
    return this.tableHeight;
  }

  @Override
  protected <T extends View & DrawableProvider> void drawInternal (T view, Canvas c, Receiver preview, Receiver receiver, @Nullable ComplexReceiver iconReceiver) {
    drawBubbleInternal(view, getDrawWidth(view), c, preview, receiver, iconReceiver);
  }

  @Override
  protected void drawBubbleInternal (@Nullable View view, int contentWidth, Canvas c, @Nullable Receiver preview, @Nullable Receiver receiver, @Nullable ComplexReceiver iconReceiver) {
    final TdApi.PageBlockTable table = (TdApi.PageBlockTable) this.block;
    final int horizontalMargin = isRichMessage ? 0 : Screen.dp(MARGIN_HORIZONTAL);
    final int verticalPadding = Screen.dp(isRichMessage ? BUBBLE_PADDING_VERTICAL : PADDING_VERTICAL);
    final int outerSave = Views.save(c);
    if (isRichMessage) {
      c.clipRect(horizontalMargin, getContentTop(), horizontalMargin + viewportWidth, getContentTop() + tableHeight);
      if (scrollX != 0f) {
        c.translate(-scrollX, 0f);
      }
    }
    for (Cell cell : cellsList) {
      if (cell.cell.isHeader || (table.isStriped && cell.cellPositionStartY() % 2 == 0)) {
        final int fillColor;
        if (isRichMessage) {
          fillColor = cell.cell.isHeader
            ? Theme.bubbleTableBackgroundColor(isOutgoingBubble)
            : 0x0a000000;
        } else {
          fillColor = Theme.backgroundColor();
        }
        c.drawRect(cell.bounds, Paints.fillingPaint(fillColor));
      }
      if (table.isBordered) {
        if (isRichMessage) {
          if (bubbleBorderPaint == null) {
            bubbleBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            bubbleBorderPaint.setStyle(Paint.Style.STROKE);
            bubbleBorderPaint.setStrokeWidth(Screen.dpf(0.66f));
          }
          bubbleBorderPaint.setColor(Theme.bubbleTableBorderColor(isOutgoingBubble));
          c.drawRect(cell.bounds, bubbleBorderPaint);
        } else {
          c.drawRect(cell.bounds, Paints.strokeSeparatorPaint(Theme.separatorColor()));
        }
      }
      if (cell.text != null) {
        int restoreCount = Views.save(c);
        c.clipRect(cell.bounds);
        int y;
        switch (cell.cell.valign.getConstructor()) {
          case TdApi.PageBlockVerticalAlignmentTop.CONSTRUCTOR:
            y = cell.bounds.top + verticalPadding;
            break;
          case TdApi.PageBlockVerticalAlignmentMiddle.CONSTRUCTOR:
            y = cell.bounds.centerY() - (cell.text.getHeight() - cell.text.getLineSpacing()) / 2;
            break;
          case TdApi.PageBlockVerticalAlignmentBottom.CONSTRUCTOR:
            y = cell.bounds.bottom - verticalPadding - cell.text.getHeight();
            break;
          default:
            throw new UnsupportedOperationException(cell.toString());
        }
        cell.text.draw(c, cell.bounds.left + Screen.dp(PADDING_HORIZONTAL), cell.bounds.right - Screen.dp(PADDING_HORIZONTAL), 0, y, null, 1f, iconReceiver);
        Views.restore(c, restoreCount);
      }
    }
    Views.restore(c, outerSave);
  }

  @Override
  @Nullable
  public String getTextToCopy () {
    if (cellsList.length == 0) {
      return null;
    }
    StringBuilder sb = new StringBuilder();
    int lastY = -1;
    for (Cell cell : cellsList) {
      if (cell.text == null) {
        continue;
      }
      if (lastY != -1) {
        sb.append(cell.cellPositionStartY() != lastY ? '\n' : '\t');
      }
      lastY = cell.cellPositionStartY();
      sb.append(cell.text.getText());
    }
    return sb.length() > 0 ? sb.toString() : null;
  }

  @Override
  public void performDestroy () {
    for (Cell cell : cellsList) {
      cell.performDestroy();
    }
  }

  private static class TableLayout {
    public final float[] columnWidth;
    public final float[] rowHeight;
    public final float[] cellsX;
    public final float[] cellsY;
    public final int tableWidth;
    public final int tableHeight;

    private TableLayout (float[] columnWidth, float[] rowHeight) {
      this.columnWidth = columnWidth;
      this.rowHeight = rowHeight;
      this.cellsX = computeCordsArray(columnWidth);
      this.cellsY = computeCordsArray(rowHeight);
      this.tableWidth = Math.round(cellsX[cellsX.length - 1]);
      this.tableHeight = Math.round(cellsY[cellsY.length - 1]);
    }

    public static float[] computeCordsArray (float[] size) {
      final float[] cords = new float[size.length + 1];
      for (int a = 0; a < size.length; a++) {
        cords[a + 1] = cords[a] + size[a];
      }

      return cords;
    }

    public static float[] computeCordsArrayY (Cell[] cells, int rowsCount, int metricType) {
      float[] rowHeight = new float[rowsCount];

      for (Cell cell : cells) {
        final float height = cell.height(metricType);
        for (int row = cell.cellPositionStartY(); row < cell.cellPositionEndY(); row++) {
          rowHeight[row] = Math.max(rowHeight[row], height / cell.cell.rowspan);
        }
      }

      return computeCordsArray(rowHeight);
    }

    public static TableLayout valueOf (Cell[] cells, int columnsCount, int rowsCount, int metricType) {
      float[] columnWidth = new float[columnsCount];
      float[] rowHeight = new float[rowsCount];

      for (Cell cell : cells) {
        final float width = cell.width(metricType);
        for (int column = cell.cellPositionStartX(); column < cell.cellPositionEndX(); column++) {
          columnWidth[column] = Math.max(columnWidth[column], width / cell.cell.colspan);
        }
        final float height = cell.height(metricType);
        for (int row = cell.cellPositionStartY(); row < cell.cellPositionEndY(); row++) {
          rowHeight[row] = Math.max(rowHeight[row], height / cell.cell.rowspan);
        }
      }

      return new TableLayout(columnWidth, rowHeight);
    }
  }

  private static class Cell implements Destroyable {
    private static final int METRIC_TYPE_MAX = 0;
    private static final int METRIC_TYPE_MIN = 1;
    private static final int METRIC_TYPE_CURRENT = 2;

    private final PageBlockTable parent;
    private final @NonNull TdApi.PageBlockTableCell cell;
    private final int cellPositionX, cellPositionY;
    private final int iconCount;

    private int heightForMinimalPossibleWidth;
    private int heightForMaximalPossibleWidth;
    private int minimalPossibleWidth;
    private int maximalPossibleWidth;

    private final @Nullable FormattedText formattedText;
    private @Nullable Text text;

    private final Rect bounds = new Rect();

    public Cell (PageBlockTable parent, @NonNull TdApi.PageBlockTableCell cell, int cellPositionX, int cellPositionY, @Nullable FormattedText formattedText) {
      this.parent = parent;
      this.cell = cell;
      this.cellPositionX = cellPositionX;
      this.cellPositionY = cellPositionY;
      this.formattedText = formattedText;
      this.iconCount = formattedText != null ? formattedText.getIconCount() : 0;
    }

    public int width (int metricType) {
      if (metricType == METRIC_TYPE_CURRENT) {
        return width();
      }
      return ((metricType == METRIC_TYPE_MIN ? minimalPossibleWidth : maximalPossibleWidth) + Screen.dp(PADDING_HORIZONTAL) * 2);
    }

    private int getVerticalPadding () {
      return Screen.dp(parent.isRichMessage ? BUBBLE_PADDING_VERTICAL : PADDING_VERTICAL);
    }

    public int height (int metricType) {
      if (metricType == METRIC_TYPE_CURRENT) {
        return height();
      }
      return (metricType == METRIC_TYPE_MIN ? heightForMinimalPossibleWidth : heightForMaximalPossibleWidth) + getVerticalPadding() * 2;
    }

    public int cellPositionStartX () {
      return cellPositionX;
    }

    public int cellPositionEndX () {
      return cellPositionX + cell.colspan;
    }

    public int cellPositionStartY () {
      return cellPositionY;
    }

    public int cellPositionEndY () {
      return cellPositionY + cell.rowspan;
    }

    public int width () {
      return text != null ? text.getWidth() + Screen.dp(PADDING_HORIZONTAL) * 2 : 0;
    }

    public int height () {
      return text != null ? text.getHeight() + getVerticalPadding() * 2 : 0;
    }

    public void prepareToBuild (int maxCellWidth) {
      if (formattedText != null) {
        if (text != null) {
          text.performDestroy();
        }

        final int maxTextWidth = maxCellWidth - Screen.dp(PADDING_HORIZONTAL) * 2;

        Text.Builder b = new Text.Builder(formattedText.text, maxTextWidth, PageBlockRichText.getParagraphProvider(),
          parent.isRichMessage ? (parent.isOutgoingBubble ? TextColorSets.BubbleOut.NORMAL : TextColorSets.BubbleIn.NORMAL) : TextColorSets.InstantView.NORMAL)
          .entities(formattedText.entities, (text, specificMedia) -> {
            for (View view : parent.currentViews) {
              if (view instanceof PageBlockView) {
                if (!text.invalidateMediaContent(((PageBlockView) view).getIconReceiver(), specificMedia)) {
                  ((PageBlockView) view).invalidateIconsContent(parent);
                }
              } else {
                view.invalidate();
              }
            }
          })
          .textFlags(Text.FLAG_ARTICLE | Text.FLAG_CUSTOM_LONG_PRESS | Text.FLAG_ALWAYS_BREAK)
          .viewProvider(parent.currentViews);
        switch (cell.align.getConstructor()) {
          case TdApi.PageBlockHorizontalAlignmentLeft.CONSTRUCTOR:
            break;
          case TdApi.PageBlockHorizontalAlignmentCenter.CONSTRUCTOR:
            b.addFlags(Text.FLAG_ALIGN_CENTER);
            break;
          case TdApi.PageBlockHorizontalAlignmentRight.CONSTRUCTOR:
            b.addFlags(Text.FLAG_ALIGN_RIGHT);
            break;
        }
        text = b.build();

        minimalPossibleWidth = text.getWidth();
        heightForMinimalPossibleWidth = text.getHeight();

        text.setTextFlag(Text.FLAG_ALWAYS_BREAK, false);
        text.changeMaxWidth(maxTextWidth, true);

        maximalPossibleWidth = text.getWidth();
        heightForMaximalPossibleWidth = text.getHeight();
      } else {
        text = null;
        minimalPossibleWidth = 0;
        heightForMinimalPossibleWidth = 0;
        maximalPossibleWidth = 0;
        heightForMaximalPossibleWidth = 0;
      }
    }

    public void build (int maxCellWidth) {
      if (text != null) {
        text.changeMaxWidth(maxCellWidth - Screen.dp(PADDING_HORIZONTAL) * 2);
      }
    }

    @Override
    public void performDestroy () {
      if (text != null) {
        text.performDestroy();
      }
    }
  }
}

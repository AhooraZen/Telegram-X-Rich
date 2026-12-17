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
 *
 * File created on 23/02/2017
 */
package org.thunderdog.challegram.data;

import android.graphics.Canvas;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.loader.ComplexReceiver;
import org.thunderdog.challegram.loader.DoubleImageReceiver;
import org.thunderdog.challegram.loader.ImageReceiver;
import org.thunderdog.challegram.loader.Receiver;
import org.thunderdog.challegram.loader.gif.GifReceiver;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.player.TGPlayerController;
import org.thunderdog.challegram.telegram.TdlibUi;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.util.DrawableProvider;
import org.thunderdog.challegram.util.text.Text;
import org.thunderdog.challegram.util.text.TextColorSet;
import org.thunderdog.challegram.util.text.TextColorSets;
import org.thunderdog.challegram.util.text.TextStyleProvider;

import java.util.ArrayList;
import java.util.List;

import me.vkryl.android.util.MultipleViewProvider;
import me.vkryl.android.util.ViewProvider;
import me.vkryl.android.widget.FrameLayoutFix;
import tgx.td.Td;

public abstract class PageBlock {
  protected final ViewController<?> context;
  protected final TdApi.PageBlock block;
  protected final int quoteLevel;
  protected MultipleViewProvider currentViews;

  protected boolean mergeBottom, mergeTop;
  protected boolean isRichMessage;
  protected boolean isOutgoingBubble;
  protected @Nullable TGMessage parentMessage;

  public PageBlock (ViewController<?> context, TdApi.PageBlock block, int quoteLevel) {
    this.context = context;
    this.block = block;
    this.quoteLevel = quoteLevel;
    this.currentViews = new MultipleViewProvider();
  }

  public final boolean isRichMessage () {
    return isRichMessage;
  }

  public final boolean isOutgoingBubble () {
    return isOutgoingBubble;
  }

  public void setRichMessage (boolean isRichMessage, boolean isOutgoingBubble) {
    this.isRichMessage = isRichMessage;
    this.isOutgoingBubble = isOutgoingBubble;
  }

  public void setParentMessage (@Nullable TGMessage parentMessage) {
    this.parentMessage = parentMessage;
  }

  @Nullable
  public final TGMessage getParentMessage () {
    return parentMessage;
  }

  protected final int getDrawWidth (@Nullable View view) {
    return (isRichMessage || view == null) ? maxWidth : view.getMeasuredWidth();
  }

  @Nullable
  protected final Text.ClickCallback getClickCallback () {
    if (parentMessage != null) {
      return parentMessage.clickCallback();
    }
    return context instanceof Text.ClickCallback ? (Text.ClickCallback) context : null;
  }

  public boolean isHorizontalDragActive () {
    return false;
  }

  @Nullable
  public String getTextToCopy () {
    return null;
  }

  public ViewController<?> parent () {
    return context;
  }

  public TdApi.PageBlock getOriginalBlock () {
    return block;
  }

  private PageBlock chatLinkBlock;

  private String anchor;
  private boolean anchorIsBottom;

  public final void setAnchor (String anchor, boolean isBottom) {
    this.anchor = anchor;
    this.anchorIsBottom = isBottom;
  }

  public boolean belongsToBlock (PageBlock pageBlock) {
    return pageBlock == this || (pageBlock != null && chatLinkBlock == pageBlock);
  }

  public void requestIcons (ComplexReceiver receiver) {
    if (chatLinkBlock != null) {
      chatLinkBlock.requestIcons(receiver);
    } else {
      receiver.clear();
    }
  }

  public String getAnchor () {
    return this.anchor;
  }

  public boolean isAnchorOnBottom () {
    return anchorIsBottom;
  }

  protected boolean isPost;

  public boolean isPost () {
    return true;
  }

  public void setIsPost () {
    this.isPost = true;
  }

  public boolean isClickable () {
    return false;
  }

  public boolean onClick (View view, boolean isLongPress) {
    return false;
  }

  protected ListItemInfo[] listItemInfo;

  public void setListItem (ListItemInfo[] info) {
    this.listItemInfo = info;
  }

  protected PageBlock details;

  public void setDetails (PageBlock details) {
    this.details = details;
  }

  public @Nullable PageBlock getDetails () {
    return details;
  }

  protected int detailsHeaderItemCount, detailsFooterItemCount;

  public void setDetailsDecorations (int headerItemCount, int footerItemCount) {

  }

  public boolean isChildOf (@NonNull PageBlock pageBlock) {
    PageBlock details = this.details;
    while (details != null) {
      if (details == pageBlock)
        return true;
      details = details.details;
    }
    return false;
  }

  public boolean isIndependent () {
    return listItemInfo == null && details == null && !isPost;
  }

  public ListItemInfo[] getListItem () {
    return listItemInfo;
  }

  public void mergeWith (PageBlock topBlock) {
    mergeTop = true;
    topBlock.mergeBottom = true;
  }

  public final ViewProvider getViewProvider () {
    return currentViews;
  }

  public final void attachToView (View view) {
    currentViews.attachToView(view);
  }

  public final void detachFromView (View view) {
    currentViews.detachFromView(view);
  }

  public abstract int getRelatedViewType ();

  private int maxWidth;
  private int computedHeight;

  protected int getMaxWidth () {
    return maxWidth;
  }

  public final void invalidateHeight (View view) {
    final int lastWidth = this.maxWidth;
    if (lastWidth != 0) {
      this.maxWidth = 0;
      final int lastHeight = computedHeight;
      computedHeight = computeHeight(view, lastWidth);
      if (chatLinkBlock != null) {
        computedHeight = Math.max(chatLinkBlock.getHeight(view, lastWidth), computedHeight);
      }
      if (lastHeight != computedHeight) {
        currentViews.requestLayout();
      }
    }
  }

  public boolean allowScrolling () {
    return false;
  }

  protected final int getComputedHeight () {
    return computedHeight;
  }

  public final int getHeight (int width) {
    return getHeight(null, width);
  }

  public final int getHeight (@Nullable View view, int width) {
    if (width != maxWidth && width != 0) {
      computedHeight = computeHeight(view, width);
      if (chatLinkBlock != null) {
        computedHeight = Math.max(chatLinkBlock.getHeight(view, width), computedHeight);
      }
      maxWidth = width;
    }
    return computedHeight;
  }

  public void initializeLayout (View view, View parent) {
    // override
  }

  public void applyLayoutMargins (View view, FrameLayoutFix.LayoutParams params, int viewWidth, int viewHeight) {
    // override
  }

  protected abstract int computeHeight (View view, int width);

  public void requestPreview (DoubleImageReceiver receiver) { }
  public void requestImage (ImageReceiver receiver) { }
  public void requestGif (GifReceiver receiver) { }
  public void requestFiles (ComplexReceiver receiver, boolean invalidate) { }
  public int getImageContentRadius () { return 0; }
  public void autoDownloadContent () { }

  public final boolean onTouchEvent (View view, MotionEvent e) {
    if (chatLinkBlock != null) {
      int deltaY = getContentTop() + getContentHeight() - chatLinkBlock.getComputedHeight();
      e.offsetLocation(0, -deltaY);
      if (chatLinkBlock.onTouchEvent(view, e))
        return true;
      e.offsetLocation(0, deltaY);
    }
    return handleTouchEvent(view, e);
  }

  public int getCustomWidth () {
    return -1;
  }

  protected abstract boolean handleTouchEvent (View view, MotionEvent e);

  protected final int getMinimumContentPadding (boolean leftEdge) {
    return isPost ? Screen.dp(PageBlockRichText.TEXT_HORIZONTAL_OFFSET) + (leftEdge ? Screen.dp(12f) : getDefaultContentPadding(leftEdge)) : getDefaultContentPadding(leftEdge);
  }

  protected int getDefaultContentPadding (boolean leftEdge) {
    if (listItemInfo != null) {
      if (isRichMessage) {
        if (!leftEdge) {
          return 0;
        }
        ListItemInfo deepest = listItemInfo[listItemInfo.length - 1];
        return Math.max(Screen.dp(16f), Math.round(deepest.list.maxLabelWidth));
      }
      return (isPost || !leftEdge) ? Screen.dp(PageBlockRichText.TEXT_HORIZONTAL_OFFSET) : Screen.dp(10f);
    }
    return 0;
  }

  protected abstract int getContentTop ();
  protected abstract int getContentHeight ();
  public int getBulletTop () {
    return getContentTop();
  }
  public boolean hasChildAnchor (@NonNull String anchor) {
    return false;
  }
  public int getChildAnchorTop (@NonNull String anchor, int viewWidth) {
    return 0;
  }
  public int getBackgroundColorId () {
    return ColorId.filling;
  }

  protected int getTotalContentPadding () {
    return getMinimumContentPadding(true) - getMinimumContentPadding(false);
  }

  public final <T extends View & DrawableProvider> void draw (T view, Canvas c, Receiver preview, Receiver receiver, @Nullable ComplexReceiver iconReceiver) {
    drawInternalBridge(view, getDrawWidth(view), c, preview, receiver, iconReceiver);
  }

  public final void draw (Canvas c, int contentWidth, @Nullable Receiver preview, @Nullable Receiver receiver, @Nullable ComplexReceiver iconReceiver) {
    draw(null, contentWidth, c, preview, receiver, iconReceiver);
  }

  public final void draw (@Nullable View view, int contentWidth, Canvas c, @Nullable Receiver preview, @Nullable Receiver receiver, @Nullable ComplexReceiver iconReceiver) {
    if (contentWidth > 0 && contentWidth != maxWidth) {
      getHeight(view, contentWidth);
    }
    drawInternalBridge(view, contentWidth, c, preview, receiver, iconReceiver);
  }

  @SuppressWarnings("unchecked")
  private <T extends View & DrawableProvider> void drawInternalBridge (@Nullable View view, int contentWidth, Canvas c, @Nullable Receiver preview, @Nullable Receiver receiver, @Nullable ComplexReceiver iconReceiver) {
    if (isPost) {
      final int lineColor = Theme.getColor(isRichMessage ? (isOutgoingBubble ? ColorId.bubbleOut_blockQuoteLine : ColorId.bubbleIn_blockQuoteLine) : ColorId.iv_blockQuoteLine);
      RectF rectF = Paints.getRectF();
      int lineWidth = Screen.dp(3f);
      int linePadding = Screen.dp(8f) / 2;
      int contentLeft = isRichMessage ? 0 : Screen.dp(PageBlockRichText.TEXT_HORIZONTAL_OFFSET);
      int contentTop = getContentTop();
      int contentHeight = getContentHeight();

      rectF.top = contentTop - linePadding;
      rectF.bottom = contentTop + linePadding + contentHeight + Screen.dp(!mergeBottom ? 1.5f : 0);
      rectF.left = contentLeft;
      rectF.right = contentLeft + lineWidth;
      c.drawRoundRect(rectF, lineWidth / 2f, lineWidth / 2f, Paints.fillingPaint(lineColor));

      if (mergeTop) {
        c.drawRect(rectF.left, 0, rectF.right, rectF.top + lineWidth, Paints.fillingPaint(lineColor));
      }
      if (mergeBottom) {
        c.drawRect(rectF.left, rectF.bottom - lineWidth, rectF.right, getComputedHeight(), Paints.fillingPaint(lineColor));
      }
    }
    if (view instanceof DrawableProvider && !isRichMessage) {
      drawInternal((T) view, c, preview, receiver, iconReceiver);
    } else {
      drawBubbleInternal(view, contentWidth, c, preview, receiver, iconReceiver);
    }
    if (chatLinkBlock != null) {
      int saveCount = Views.save(c);
      c.translate(0, getContentTop() + getContentHeight() - chatLinkBlock.getComputedHeight());
      chatLinkBlock.setRichMessage(isRichMessage, isOutgoingBubble);
      chatLinkBlock.setParentMessage(parentMessage);
      chatLinkBlock.draw(view, contentWidth, c, null, null, iconReceiver);
      Views.restore(c, saveCount);
    }
  }

  protected void drawBubbleInternal (@Nullable View view, int contentWidth, Canvas c, @Nullable Receiver preview, @Nullable Receiver receiver, @Nullable ComplexReceiver iconReceiver) {
    if (view instanceof DrawableProvider) {
      drawInternalHelper(view, c, preview, receiver, iconReceiver);
    }
  }

  @SuppressWarnings("unchecked")
  private <T extends View & DrawableProvider> void drawInternalHelper (View view, Canvas c, Receiver preview, Receiver receiver, @Nullable ComplexReceiver iconReceiver) {
    drawInternal((T) view, c, preview, receiver, iconReceiver);
  }

  protected abstract <T extends View & DrawableProvider> void drawInternal (T view, Canvas c, Receiver preview, Receiver receiver, @Nullable ComplexReceiver iconReceiver);

  public static class ListInfo {
    public final TdApi.PageBlockList list;
    public float maxLabelWidth;

    public ListInfo (TdApi.PageBlockList list) {
      this.list = list;
    }
  }

  public static class ListItemInfo {
    public final ListInfo list;
    public final int itemIndex;
    public final Text label;
    public PageBlock firstBlock;

    public ListItemInfo (ListInfo list, int itemIndex, String label, TextStyleProvider provider) {
      this(list, itemIndex, label, provider, TextColorSets.InstantView.NORMAL);
    }

    public ListItemInfo (ListInfo list, int itemIndex, String label, TextStyleProvider provider, TextColorSet colorSet) {
      this.list = list;
      this.itemIndex = itemIndex;
      this.label = new Text.Builder(label, Screen.dp(100f), provider, colorSet).build();
    }
  }

  public static class ParseContext {
    public final String url;
    public final boolean isRtl;
    public final TGPlayerController.PlayListBuilder playListBuilder;
    public final boolean isRichMessage;
    public final boolean isOutgoingBubble;
    public final @Nullable TGMessage parentMessage;

    private PageBlock lastBlock;
    private String nextAnchor;
    private boolean isCover;
    private boolean isPost;
    private boolean isClosed;
    private PageBlock coverBlock;
    private final int viewCount;

    private ListItemInfo[] openedList;
    private PageBlock detailsBlock;
    private final List<TdApi.PageBlock> openQuotes = new ArrayList<>();

    public ParseContext (String url, TdApi.WebPageInstantView instantView, TGPlayerController.PlayListBuilder playListBuilder) {
      this.url = url;
      this.isRtl = instantView.isRtl;
      this.viewCount = instantView.viewCount;
      this.playListBuilder = playListBuilder;
      this.isRichMessage = false;
      this.isOutgoingBubble = false;
      this.parentMessage = null;
    }

    public ParseContext (@Nullable TGMessage parentMessage, boolean isOutgoingBubble) {
      this.url = null;
      this.isRtl = false;
      this.viewCount = 0;
      this.playListBuilder = null;
      this.isRichMessage = true;
      this.isOutgoingBubble = isOutgoingBubble;
      this.parentMessage = parentMessage;
    }

    private int quoteLevel () {
      return openQuotes.size();
    }

    private void processCaption (ViewController<?> parent, @NonNull TdApi.PageBlock mediaBlock, @Nullable TdApi.PageBlockCaption caption, @Nullable TdlibUi.UrlOpenParameters openParameters, List<PageBlock> out) {
      if (caption == null) {
        return;
      }
      final int quoteLevel = quoteLevel();
      PageBlockRichText captionBlock = null;
      boolean needMerge = (lastBlock != null && lastBlock.block == mediaBlock) || mediaBlock.getConstructor() == TdApi.PageBlockEmbeddedPost.CONSTRUCTOR;
      if (!Td.isEmpty(caption.text)) {
        captionBlock = new PageBlockRichText(parent, mediaBlock, quoteLevel, caption, false, isCover, isRichMessage, isOutgoingBubble, openParameters);
        if (needMerge) {
          captionBlock.mergeWith(lastBlock);
        }
        process(captionBlock, out);
      }
      if (!Td.isEmpty(caption.credit)) {
        PageBlockRichText credit = new PageBlockRichText(parent, mediaBlock, quoteLevel, caption, true, isCover, isRichMessage, isOutgoingBubble, openParameters);
        if (captionBlock != null || needMerge) {
          credit.mergeWith(captionBlock != null ? captionBlock : lastBlock);
        }
        process(credit, out);
      }
    }

    private boolean hasKicker;

    private void setClosed (boolean isClosed, ViewController<?> context, List<PageBlock> out, boolean needOffset) {
      if (isRichMessage) {
        return;
      }
      if (this.isClosed != isClosed) {
        this.isClosed = isClosed;
        if (needOffset && isClosed && !((lastBlock != null && lastBlock.block != null) && (lastBlock.block.getConstructor() == TdApi.PageBlockDetails.CONSTRUCTOR || lastBlock.block.getConstructor() == TdApi.PageBlockChatLink.CONSTRUCTOR))) {
          processImpl(new PageBlockSimple(context, ListItem.TYPE_EMPTY_OFFSET_NO_HEAD, ColorId.filling), out);
        }
        processImpl(new PageBlockSimple(context, isClosed ? ListItem.TYPE_SHADOW_BOTTOM : ListItem.TYPE_SHADOW_TOP, 0), out);
        if (needOffset && !isClosed) {
          processImpl(new PageBlockSimple(context, ListItem.TYPE_EMPTY_OFFSET_NO_HEAD, ColorId.filling), out);
        }
      }
    }

    private void process (PageBlock block, List<PageBlock> out) {
      if (!isRichMessage) {
        TdApi.PageBlock pageBlock = block.block;
        if (pageBlock != null) {
          setClosed(!isPost && openedList == null && detailsBlock == null && (pageBlock.getConstructor() == TdApi.PageBlockFooter.CONSTRUCTOR), block.context, out, pageBlock.getConstructor() != TdApi.PageBlockChatLink.CONSTRUCTOR);
        }
        if (lastBlock != null && (lastBlock != detailsBlock && ((lastBlock.block != null && lastBlock.block.getConstructor() == TdApi.PageBlockDetails.CONSTRUCTOR) || (lastBlock.details != null && lastBlock.details != detailsBlock)))) {
          processImpl(new PageBlockSimple(block.context, ListItem.TYPE_EMPTY_OFFSET_NO_HEAD, ColorId.filling), out);
        }
      }
      processImpl(block, out);
    }

    private void processImpl (PageBlock block, List<PageBlock> out) {
      if (isRichMessage) {
        block.setRichMessage(true, isOutgoingBubble);
        block.setParentMessage(parentMessage);
      }
      if (nextAnchor != null) {
        block.setAnchor(nextAnchor, false);
        nextAnchor = null;
      }
      if (isCover && block instanceof PageBlockMedia) {
        ((PageBlockMedia) block).setIsCover();
      }

      if (isPost) {
        block.setIsPost();
        if (lastBlock != null && lastBlock.isPost) {
          block.mergeWith(lastBlock);
        }
      }

      if (openedList != null && !(block instanceof PageBlockSimple)) {
        if (openedList[openedList.length - 1].firstBlock == null) {
          openedList[openedList.length - 1].firstBlock = block;
        }
        block.setListItem(openedList);
      }
      if (detailsBlock != null) {
        block.setDetails(detailsBlock);
      }

      out.add(lastBlock = block);
    }

    private void setAnchor (String anchor) {
      if (lastBlock != null) {
        lastBlock.setAnchor(anchor, true);
      }
      nextAnchor = anchor;
    }
  }

  public static List<PageBlock> parse (ViewController<?> parent, @Nullable TGMessage parentMessage, @Nullable TdApi.PageBlock[] blocks, boolean isOutgoingBubble, @Nullable TdlibUi.UrlOpenParameters openParameters) {
    if (blocks == null || blocks.length == 0) {
      return new ArrayList<>(0);
    }
    PageBlock.ParseContext context = new PageBlock.ParseContext(parentMessage, isOutgoingBubble);
    List<PageBlock> out = new ArrayList<>(blocks.length);
    for (TdApi.PageBlock rawPageBlock : blocks) {
      try {
        parse(parent, out, context, rawPageBlock, openParameters);
      } catch (UnsupportedPageBlockException ignored) {
        // Bubble mode uses safe fallback blocks
      }
    }
    applyBubbleListPadding(out);
    return out;
  }

  private static void applyBubbleListPadding (List<PageBlock> out) {
    for (int i = 0; i < out.size(); i++) {
      PageBlock block = out.get(i);
      if (block instanceof PageBlockRichText && block.listItemInfo != null) {
        boolean prevIsList = i > 0 && out.get(i - 1).listItemInfo != null;
        boolean nextIsList = i + 1 < out.size() && out.get(i + 1).listItemInfo != null;
        ((PageBlockRichText) block).setBubblePadding(prevIsList ? 3f : 6f, nextIsList ? 3f : 6f);
      }
    }
  }

  public static List<PageBlock> parse (ViewController<?> parent, String url, @NonNull TdApi.WebPageInstantView instantView, @Nullable PageBlock detailsBlock, TGPlayerController.PlayListBuilder playListBuilder, @Nullable TdlibUi.UrlOpenParameters urlOpenParameters) throws UnsupportedPageBlockException {
    PageBlock.ParseContext context = new PageBlock.ParseContext(url, instantView, playListBuilder);
    context.detailsBlock = context.lastBlock = detailsBlock;
    TdApi.PageBlock[] blocks = detailsBlock != null ? ((TdApi.PageBlockDetails) detailsBlock.getOriginalBlock()).blocks : instantView.blocks;
    boolean needPadding = (detailsBlock != null && blocks.length > 0);
    List<PageBlock> out = new ArrayList<>(blocks.length);
    if (needPadding) {
      context.process(new PageBlockSimple(parent, ListItem.TYPE_EMPTY_OFFSET_NO_HEAD, ColorId.filling), out);
    }
    for (TdApi.PageBlock rawPageBlock : blocks) {
      parse(parent, out, context, rawPageBlock, urlOpenParameters);
    }
    if (needPadding) {
      context.process(new PageBlockSimple(parent, ListItem.TYPE_EMPTY_OFFSET_NO_HEAD, ColorId.filling), out);
    }
    if (detailsBlock == null) {
      context.setClosed(true, parent, out, true);
      boolean needReportButton = !parent.tdlib().isKnownHost(url, true);
      if (instantView.viewCount > 0 || needReportButton) {
        // TODO view counter + "Wrong layout?"
      }
    }
    return out;
  }

  public static class UnsupportedPageBlockException extends Exception { }

  private static void parse (ViewController<?> parent, List<PageBlock> out, ParseContext context, TdApi.PageBlock block, @Nullable TdlibUi.UrlOpenParameters openParameters) throws UnsupportedPageBlockException {
    if (block == null) {
      return;
    }
    switch (block.getConstructor()) {
      // Page cover
      case TdApi.PageBlockCover.CONSTRUCTOR: {
        TdApi.PageBlockCover cover = (TdApi.PageBlockCover) block;
        if (cover.cover == null) {
          break;
        }
        context.isCover = true;
        int index = out.size();
        parse(parent, out, context, cover.cover, openParameters);
        context.isCover = false;
        for (int i = index; i < out.size(); i++) {
          if (out.get(i).block == cover.cover) {
            context.coverBlock = out.get(i);
            break;
          }
        }
        break;
      }

      // Different variations of text blocks
      case TdApi.PageBlockTitle.CONSTRUCTOR: {
        PageBlockRichText text = new PageBlockRichText(parent, (TdApi.PageBlockTitle) block, context.quoteLevel(), out.isEmpty(), context.hasKicker, context.isRichMessage, context.isOutgoingBubble, openParameters);
        context.process(text, out);
        break;
      }
      case TdApi.PageBlockSubtitle.CONSTRUCTOR: {
        PageBlockRichText text = new PageBlockRichText(parent, (TdApi.PageBlockSubtitle) block, context.quoteLevel(), context.isRichMessage, context.isOutgoingBubble, openParameters);
        context.process(text, out);
        break;
      }
      case TdApi.PageBlockAuthorDate.CONSTRUCTOR: {
        PageBlockRichText text = new PageBlockRichText(parent, (TdApi.PageBlockAuthorDate) block, context.quoteLevel(), context.viewCount, context.isRichMessage, context.isOutgoingBubble, openParameters);
        context.process(text, out);
        break;
      }
      case TdApi.PageBlockKicker.CONSTRUCTOR: {
        PageBlockRichText text = new PageBlockRichText(parent, (TdApi.PageBlockKicker) block, context.quoteLevel(), context.isRichMessage, context.isOutgoingBubble, openParameters);
        context.process(text, out);
        context.hasKicker = true;
        break;
      }
      case TdApi.PageBlockHeader.CONSTRUCTOR: {
        PageBlockRichText text = new PageBlockRichText(parent, (TdApi.PageBlockHeader) block, context.quoteLevel(), context.isRichMessage, context.isOutgoingBubble, openParameters);
        context.process(text, out);
        break;
      }
      case TdApi.PageBlockSubheader.CONSTRUCTOR: {
        PageBlockRichText text = new PageBlockRichText(parent, (TdApi.PageBlockSubheader) block, context.quoteLevel(), context.isRichMessage, context.isOutgoingBubble, openParameters);
        context.process(text, out);
        break;
      }
      case TdApi.PageBlockParagraph.CONSTRUCTOR: {
        boolean noTopPadding = context.isRichMessage && (out.isEmpty() || (context.lastBlock != null && context.lastBlock.block != null && context.lastBlock.block.getConstructor() == TdApi.PageBlockParagraph.CONSTRUCTOR));
        PageBlockRichText text = new PageBlockRichText(parent, (TdApi.PageBlockParagraph) block, context.quoteLevel(), context.isRichMessage, context.isOutgoingBubble, noTopPadding, openParameters);
        context.process(text, out);
        break;
      }
      case TdApi.PageBlockPreformatted.CONSTRUCTOR: {
        PageBlockRichText text = new PageBlockRichText(parent, (TdApi.PageBlockPreformatted) block, context.quoteLevel(), context.isRichMessage, context.isOutgoingBubble, openParameters);
        context.process(text, out);
        break;
      }
      case TdApi.PageBlockChatLink.CONSTRUCTOR: {
        boolean added = false;
        if (context.coverBlock != null) {
          switch (context.coverBlock.getRelatedViewType()) {
            case ListItem.TYPE_PAGE_BLOCK_MEDIA:
            case ListItem.TYPE_PAGE_BLOCK_GIF:
              PageBlockRichText text = new PageBlockRichText(parent, (TdApi.PageBlockChatLink) block, context.quoteLevel(), true, context.viewCount, context.isRichMessage, context.isOutgoingBubble, openParameters);
              text.currentViews = context.coverBlock.currentViews;
              text.setRichMessage(context.isRichMessage, context.isOutgoingBubble);
              text.setParentMessage(context.parentMessage);
              context.coverBlock.chatLinkBlock = text;
              added = true;
              break;
          }
        }
        if (!added) {
          context.process(new PageBlockRichText(parent, (TdApi.PageBlockChatLink) block, context.quoteLevel(), false, context.viewCount, context.isRichMessage, context.isOutgoingBubble, openParameters), out);
        }
        break;
      }
      case TdApi.PageBlockFooter.CONSTRUCTOR: {
        PageBlockRichText text = new PageBlockRichText(parent, (TdApi.PageBlockFooter) block, context.quoteLevel(), context.isPost, context.isRichMessage, context.isOutgoingBubble, openParameters);
        context.process(text, out);
        break;
      }
      case TdApi.PageBlockBlockQuote.CONSTRUCTOR: {
        TdApi.PageBlockBlockQuote quoteRaw = (TdApi.PageBlockBlockQuote) block;
        context.openQuotes.add(quoteRaw);
        int quoteStart = out.size();
        if (quoteRaw.blocks != null) {
          for (int i = 0; i < quoteRaw.blocks.length; i++) {
            TdApi.PageBlock quoteBlock = quoteRaw.blocks[i];
            if (quoteBlock != null) {
              parse(parent, out, context, quoteBlock, openParameters);
            }
          }
        }
        boolean hasCredit = !Td.isEmpty(quoteRaw.credit);
        if (hasCredit) {
          PageBlockRichText credit = new PageBlockRichText(parent, quoteRaw, context.quoteLevel(), context.isRichMessage, context.isOutgoingBubble, openParameters);
          if (!out.isEmpty()) {
            credit.mergeWith(out.get(out.size() - 1));
          }
          context.process(credit, out);
        }
        if (context.isRichMessage && out.size() > quoteStart) {
          PageBlock firstInQuote = out.get(quoteStart);
          PageBlock lastInQuote = out.get(out.size() - 1);
          if (firstInQuote instanceof PageBlockRichText) {
            ((PageBlockRichText) firstInQuote).setBubblePadding(4f, firstInQuote == lastInQuote ? 4f : 2f);
          }
          if (lastInQuote instanceof PageBlockRichText && lastInQuote != firstInQuote) {
            ((PageBlockRichText) lastInQuote).setBubblePadding(2f, 4f);
          }
          for (int i = quoteStart; i < out.size(); i++) {
            PageBlock b = out.get(i);
            if (b instanceof PageBlockRichText) {
              ((PageBlockRichText) b).setTextPaddingRightExtra(12f);
            }
          }
        }
        context.openQuotes.remove(context.openQuotes.size() - 1);
        break;
      }
      case TdApi.PageBlockPullQuote.CONSTRUCTOR: {
        TdApi.PageBlockPullQuote quoteRaw = (TdApi.PageBlockPullQuote) block;
        PageBlockRichText quote = new PageBlockRichText(parent, quoteRaw, context.quoteLevel(), false, context.isRichMessage, context.isOutgoingBubble, openParameters);
        context.process(quote, out);
        if (!Td.isEmpty(quoteRaw.credit)) {
          PageBlockRichText credit = new PageBlockRichText(parent, quoteRaw, context.quoteLevel(), true, context.isRichMessage, context.isOutgoingBubble, openParameters);
          credit.mergeWith(quote);
          context.process(credit, out);
        }
        break;
      }

      // List of texts
      case TdApi.PageBlockList.CONSTRUCTOR: {
        TdApi.PageBlockList listRaw = (TdApi.PageBlockList) block;
        if (listRaw.items == null) {
          break;
        }
        int itemIndex = 0;
        ListInfo listInfo = new ListInfo(listRaw);
        TextColorSet listLabelColorSet = context.isRichMessage
          ? (context.isOutgoingBubble ? TextColorSets.BubbleOut.NORMAL : TextColorSets.BubbleIn.NORMAL)
          : TextColorSets.InstantView.NORMAL;
        for (TdApi.PageBlockListItem item : listRaw.items) {
          if (item == null) {
            continue;
          }
          ListItemInfo itemInfo = new ListItemInfo(listInfo, itemIndex, item.label, PageBlockRichText.getListTextProvider(), listLabelColorSet);
          if (context.isRichMessage) {
            int minWidth = (item.label != null && (item.label.equals("☑") || item.label.equals("☐"))) ? Screen.dp(26f) : Screen.dp(16f);
            listInfo.maxLabelWidth = Math.max(listInfo.maxLabelWidth, Math.max(minWidth, itemInfo.label.getWidth()));
          } else {
            listInfo.maxLabelWidth = Math.max(listInfo.maxLabelWidth, itemInfo.label.getWidth());
          }
          ListItemInfo[] lastListItemInfo = context.openedList;
          if (lastListItemInfo == null) {
            context.openedList = new ListItemInfo[] {itemInfo};
          } else {
            context.openedList = new ListItemInfo[lastListItemInfo.length + 1];
            System.arraycopy(lastListItemInfo, 0, context.openedList, 0, lastListItemInfo.length);
            context.openedList[lastListItemInfo.length] = itemInfo;
          }
          int lastSize = out.size();
          if (item.blocks != null) {
            for (TdApi.PageBlock pageBlock : item.blocks) {
              if (pageBlock != null) {
                parse(parent, out, context, pageBlock, openParameters);
              }
            }
          }
          if (out.size() - lastSize == 0) { // Empty list item
            context.process(new PageBlockRichText(parent, listRaw, context.quoteLevel(), context.isRichMessage, context.isOutgoingBubble, openParameters), out);
          }
          context.openedList = lastListItemInfo;
          itemIndex++;
        }
        break;
      }

      // Table
      case TdApi.PageBlockTable.CONSTRUCTOR: {
        TdApi.PageBlockTable tableRaw = (TdApi.PageBlockTable) block;
        if (!Td.isEmpty(tableRaw.caption)) {
          context.process(new PageBlockRichText(parent, tableRaw, context.quoteLevel(), context.isRichMessage, context.isOutgoingBubble, openParameters), out);
        }
        context.process(new PageBlockTable(parent, tableRaw, context.quoteLevel(), context.isRichMessage, context.isOutgoingBubble, openParameters), out);
        break;
      }

      case TdApi.PageBlockDetails.CONSTRUCTOR: {
        TdApi.PageBlockDetails detailsRaw = (TdApi.PageBlockDetails) block;
        PageBlockRichText details = new PageBlockRichText(parent, detailsRaw, context.quoteLevel(), context.isRichMessage, context.isOutgoingBubble, openParameters);
        if (detailsRaw.isOpen || context.isRichMessage) {
          context.process(details, out);
          PageBlock prevDetails = context.detailsBlock;
          context.detailsBlock = details;
          if (detailsRaw.blocks != null) {
            for (TdApi.PageBlock pageBlock : detailsRaw.blocks) {
              if (pageBlock != null) {
                parse(parent, out, context, pageBlock, openParameters);
              }
            }
          }
          context.detailsBlock = prevDetails;
        } else {
          context.process(details, out);
        }
        break;
      }

      // Button Row (Rich Messages)
      case TdApi.PageBlockButtonRow.CONSTRUCTOR: {
        TdApi.PageBlockButtonRow rowRaw = (TdApi.PageBlockButtonRow) block;
        context.process(new PageBlockButtonRow(parent, context.parentMessage, rowRaw, context.quoteLevel(), openParameters), out);
        break;
      }

      // Rich Message Extra PageBlocks
      case TdApi.PageBlockSectionHeading.CONSTRUCTOR: {
        TdApi.PageBlockSectionHeading headingRaw = (TdApi.PageBlockSectionHeading) block;
        TdApi.RichText headingText = headingRaw.text != null ? headingRaw.text : new TdApi.RichTextPlain("");
        context.process(new PageBlockRichText(
          parent, headingRaw, context.quoteLevel(), new TdApi.RichTextBold(headingText),
          PageBlockRichText.getSubheaderProvider(), false, 10f, 6f,
          context.isRichMessage ? 0f : PageBlockRichText.TEXT_HORIZONTAL_OFFSET,
          context.isRichMessage, context.isOutgoingBubble, openParameters
        ), out);
        break;
      }
      case TdApi.PageBlockThinking.CONSTRUCTOR: {
        TdApi.PageBlockThinking thinkingRaw = (TdApi.PageBlockThinking) block;
        TdApi.RichText thinkingText = thinkingRaw.text != null ? thinkingRaw.text : new TdApi.RichTextPlain("");
        context.process(new PageBlockRichText(
          parent, thinkingRaw, context.quoteLevel(), thinkingText,
          PageBlockRichText.getCaptionProvider(), true, 6f, 6f,
          context.isRichMessage ? 0f : PageBlockRichText.TEXT_HORIZONTAL_OFFSET,
          context.isRichMessage, context.isOutgoingBubble, openParameters
        ), out);
        break;
      }
      case TdApi.PageBlockExpandableBlockQuote.CONSTRUCTOR: {
        TdApi.PageBlockExpandableBlockQuote quoteRaw = (TdApi.PageBlockExpandableBlockQuote) block;
        context.openQuotes.add(quoteRaw);
        int quoteStart = out.size();
        if (quoteRaw.blocks != null) {
          for (TdApi.PageBlock quoteBlock : quoteRaw.blocks) {
            parse(parent, out, context, quoteBlock, openParameters);
          }
        }
        if (context.isRichMessage && out.size() > quoteStart) {
          PageBlock firstInQuote = out.get(quoteStart);
          PageBlock lastInQuote = out.get(out.size() - 1);
          if (firstInQuote instanceof PageBlockRichText) {
            ((PageBlockRichText) firstInQuote).setBubblePadding(4f, firstInQuote == lastInQuote ? 4f : 2f);
          }
          if (lastInQuote instanceof PageBlockRichText && lastInQuote != firstInQuote) {
            ((PageBlockRichText) lastInQuote).setBubblePadding(2f, 4f);
          }
          for (int i = quoteStart; i < out.size(); i++) {
            PageBlock b = out.get(i);
            if (b instanceof PageBlockRichText) {
              ((PageBlockRichText) b).setTextPaddingRightExtra(20f);
            }
          }
        }
        context.openQuotes.remove(context.openQuotes.size() - 1);
        break;
      }
      case TdApi.PageBlockMathematicalExpression.CONSTRUCTOR: {
        TdApi.PageBlockMathematicalExpression mathRaw = (TdApi.PageBlockMathematicalExpression) block;
        TdApi.RichText formula = new TdApi.RichTextPlain(mathRaw.expression != null ? mathRaw.expression : "");
        context.process(new PageBlockRichText(
          parent, mathRaw, context.quoteLevel(), formula,
          PageBlockRichText.getPreformattedProvider(), false, 6f, 6f,
          context.isRichMessage ? 0f : PageBlockRichText.TEXT_HORIZONTAL_OFFSET,
          context.isRichMessage, context.isOutgoingBubble, openParameters
        ), out);
        break;
      }
      case TdApi.PageBlockDocument.CONSTRUCTOR: {
        TdApi.PageBlockDocument docRaw = (TdApi.PageBlockDocument) block;
        String fileName = docRaw.document != null && docRaw.document.fileName != null ? docRaw.document.fileName : Lang.getString(R.string.File);
        TdApi.RichText docSummary = new TdApi.RichTextPlain(fileName);
        context.process(new PageBlockRichText(
          parent, docRaw, context.quoteLevel(), docSummary,
          PageBlockRichText.getParagraphProvider(), false, 6f, 6f,
          context.isRichMessage ? 0f : PageBlockRichText.TEXT_HORIZONTAL_OFFSET,
          context.isRichMessage, context.isOutgoingBubble, openParameters
        ), out);
        context.processCaption(parent, docRaw, docRaw.caption, openParameters, out);
        break;
      }
      case TdApi.PageBlockUnsupported.CONSTRUCTOR: {
        if (context.isRichMessage) {
          context.process(new PageBlockRichText(
            parent, block, context.quoteLevel(), new TdApi.RichTextPlain(Lang.getString(R.string.UnsupportedMessage)),
            PageBlockRichText.getCaptionProvider(), true, 6f, 6f, 0f,
            true, context.isOutgoingBubble, openParameters
          ), out);
        } else {
          throw new UnsupportedPageBlockException();
        }
        break;
      }

      // Divider
      case TdApi.PageBlockDivider.CONSTRUCTOR: {
        context.process(new PageBlockDivider(parent, block, context.quoteLevel()), out);
        break;
      }

      // Media
      case TdApi.PageBlockAnimation.CONSTRUCTOR: {
        TdApi.PageBlockAnimation mediaRaw = (TdApi.PageBlockAnimation) block;
        PageBlockMedia media = new PageBlockMedia(parent, mediaRaw, context.quoteLevel());
        context.process(media, out);
        context.processCaption(parent, mediaRaw, mediaRaw.caption, openParameters, out);
        break;
      }
      case TdApi.PageBlockPhoto.CONSTRUCTOR: {
        TdApi.PageBlockPhoto mediaRaw = (TdApi.PageBlockPhoto) block;
        PageBlockMedia media = new PageBlockMedia(parent, mediaRaw, context.quoteLevel(), null, openParameters);
        context.process(media, out);
        context.processCaption(parent, mediaRaw, mediaRaw.caption, openParameters, out);
        break;
      }
      case TdApi.PageBlockMap.CONSTRUCTOR: {
        TdApi.PageBlockMap mapRaw = (TdApi.PageBlockMap) block;
        PageBlockMedia map = new PageBlockMedia(parent, mapRaw, context.quoteLevel());
        context.process(map, out);
        context.processCaption(parent, mapRaw, mapRaw.caption, openParameters, out);
        break;
      }
      case TdApi.PageBlockVideo.CONSTRUCTOR: {
        TdApi.PageBlockVideo mediaRaw = (TdApi.PageBlockVideo) block;
        PageBlockMedia media = new PageBlockMedia(parent, mediaRaw, context.quoteLevel());
        context.process(media, out);
        context.processCaption(parent, mediaRaw, mediaRaw.caption, openParameters, out);
        break;
      }
      case TdApi.PageBlockRelatedArticles.CONSTRUCTOR: {
        TdApi.PageBlockRelatedArticles relatedRaw = (TdApi.PageBlockRelatedArticles) block;
        context.setClosed(true, parent, out, true);
        if (!Td.isEmpty(relatedRaw.header)) {
          context.setClosed(false, parent, out, true);
          PageBlockRichText header = new PageBlockRichText(parent, relatedRaw, context.quoteLevel(), context.isRichMessage, context.isOutgoingBubble, openParameters);
          context.process(header, out);
        } else {
          context.setClosed(false, parent, out, false);
        }
        if (relatedRaw.articles != null) {
          int index = 0;
          for (TdApi.PageBlockRelatedArticle related : relatedRaw.articles) {
            if (related == null) {
              continue;
            }
            if (index > 0 && !context.isRichMessage) {
              context.process(new PageBlockSimple(parent, ListItem.TYPE_SEPARATOR_FULL, ColorId.filling), out);
            }
            context.process(new PageBlockRelatedArticle(parent, relatedRaw, context.quoteLevel(), related, context.isRichMessage, context.isOutgoingBubble, openParameters), out);
            index++;
          }
        }
        context.setClosed(true, parent, out, false);
        break;
      }
      case TdApi.PageBlockCollage.CONSTRUCTOR: {
        TdApi.PageBlockCollage collageRaw = (TdApi.PageBlockCollage) block;
        if (collageRaw.blocks == null || collageRaw.blocks.length == 0) {
          break;
        }
        boolean isOk = true;
        for (TdApi.PageBlock pageBlock : collageRaw.blocks) {
          if (pageBlock == null) {
            isOk = false;
            break;
          }
          switch (pageBlock.getConstructor()) {
            case TdApi.PageBlockPhoto.CONSTRUCTOR:
            case TdApi.PageBlockVideo.CONSTRUCTOR:
            case TdApi.PageBlockAnimation.CONSTRUCTOR: {
              continue;
            }
          }
          isOk = false;
          break;
        }
        if (isOk) {
          PageBlockMedia collage = new PageBlockMedia(parent, collageRaw, context.quoteLevel());
          context.process(collage, out);
          context.processCaption(parent, collageRaw, collageRaw.caption, openParameters, out);
        }
        break;
      }
      case TdApi.PageBlockSlideshow.CONSTRUCTOR: {
        TdApi.PageBlockSlideshow slideshowRaw = (TdApi.PageBlockSlideshow) block;

        if (slideshowRaw.blocks == null || slideshowRaw.blocks.length == 0) {
          break;
        }

        boolean isOk = true;
        for (TdApi.PageBlock pageBlock : slideshowRaw.blocks) {
          if (pageBlock == null) {
            isOk = false;
            break;
          }
          switch (pageBlock.getConstructor()) {
            case TdApi.PageBlockPhoto.CONSTRUCTOR:
            case TdApi.PageBlockVideo.CONSTRUCTOR:
            case TdApi.PageBlockAnimation.CONSTRUCTOR: {
              continue;
            }
          }
          isOk = false;
          break;
        }
        if (isOk) {
          PageBlockMedia slideshow = new PageBlockMedia(parent, slideshowRaw, context.quoteLevel());
          context.process(slideshow, out);
          context.processCaption(parent, slideshowRaw, slideshowRaw.caption, openParameters, out);
        }
        break;
      }

      // File
      case TdApi.PageBlockAudio.CONSTRUCTOR: {
        TdApi.PageBlockAudio audioRaw = (TdApi.PageBlockAudio) block;
        if (audioRaw.audio != null) {
          PageBlockFile audio = new PageBlockFile(parent, audioRaw, context.quoteLevel(), context.url, context.playListBuilder);
          context.process(audio, out);
        }
        context.processCaption(parent, audioRaw, audioRaw.caption, openParameters, out);
        break;
      }
      case TdApi.PageBlockVoiceNote.CONSTRUCTOR: {
        TdApi.PageBlockVoiceNote voiceNoteRaw = (TdApi.PageBlockVoiceNote) block;
        if (voiceNoteRaw.voiceNote != null) {
          PageBlockFile voiceNote = new PageBlockFile(parent, voiceNoteRaw, context.quoteLevel(), context.url, context.playListBuilder);
          context.process(voiceNote, out);
        }
        context.processCaption(parent, voiceNoteRaw, voiceNoteRaw.caption, openParameters, out);
        break;
      }

      // Invisible anchor
      case TdApi.PageBlockAnchor.CONSTRUCTOR: {
        TdApi.PageBlockAnchor anchor = (TdApi.PageBlockAnchor) block;
        context.setAnchor(anchor.name);
        break;
      }

      // Embeddeds
      case TdApi.PageBlockEmbedded.CONSTRUCTOR: {
        TdApi.PageBlockEmbedded embeddedRaw = (TdApi.PageBlockEmbedded) block;
        PageBlockMedia embedded = null;
        if (embeddedRaw.posterPhoto != null) {
          EmbeddedService service = EmbeddedService.parse(embeddedRaw);
          if (service != null) {
            TdApi.PageBlockPhoto fakePhoto = new TdApi.PageBlockPhoto(embeddedRaw.posterPhoto, embeddedRaw.caption, null, false);
            embedded = new PageBlockMedia(parent, fakePhoto, context.quoteLevel(), service, null);
          }
        }
        if (embedded == null) {
          embedded = new PageBlockMedia(parent, embeddedRaw, context.quoteLevel());
        }
        context.process(embedded, out);
        context.processCaption(parent, embeddedRaw, embeddedRaw.caption, openParameters, out);
        break;
      }
      case TdApi.PageBlockEmbeddedPost.CONSTRUCTOR: {
        TdApi.PageBlockEmbeddedPost postRaw = (TdApi.PageBlockEmbeddedPost) block;

        context.isPost = true;
        context.lastBlock = null;

        PageBlockRichText author = new PageBlockRichText(parent, postRaw, context.quoteLevel(), context.isRichMessage, context.isOutgoingBubble, openParameters);
        context.process(author, out);
        if (postRaw.blocks != null) {
          for (TdApi.PageBlock pageBlock : postRaw.blocks) {
            if (pageBlock != null) {
              parse(parent, out, context, pageBlock, openParameters);
            }
          }
        }
        context.processCaption(parent, postRaw, postRaw.caption, openParameters, out);

        context.isPost = false;

        break;
      }

      default: {
        if (context.isRichMessage) {
          context.process(new PageBlockRichText(
            parent, block, context.quoteLevel(), new TdApi.RichTextPlain(Lang.getString(R.string.UnsupportedMessage)),
            PageBlockRichText.getCaptionProvider(), true, 6f, 6f, 0f,
            true, context.isOutgoingBubble, openParameters
          ), out);
          break;
        }
        throw new UnsupportedOperationException(block.toString());
      }
    }
  }
}

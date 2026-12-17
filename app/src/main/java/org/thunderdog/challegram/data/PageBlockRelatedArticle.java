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
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.loader.ComplexReceiver;
import org.thunderdog.challegram.loader.DoubleImageReceiver;
import org.thunderdog.challegram.loader.ImageFile;
import org.thunderdog.challegram.loader.ImageFileLocal;
import org.thunderdog.challegram.loader.ImageReceiver;
import org.thunderdog.challegram.loader.Receiver;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.TdlibUi;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.util.DrawableProvider;
import org.thunderdog.challegram.util.text.Text;
import org.thunderdog.challegram.util.text.TextColorSet;
import org.thunderdog.challegram.util.text.TextColorSets;
import org.thunderdog.challegram.util.text.TextWrapper;

import me.vkryl.core.StringUtils;
import tgx.td.Td;

public class PageBlockRelatedArticle extends PageBlock {
  private final TdApi.PageBlockRelatedArticle article;

  private TextWrapper title, description, info;
  private ImageFile miniThumbnail, preview, photo;
  @Nullable
  private final TdlibUi.UrlOpenParameters openParameters;

  public PageBlockRelatedArticle (ViewController<?> context, TdApi.PageBlockRelatedArticles articles, int quoteLevel, TdApi.PageBlockRelatedArticle article, @Nullable TdlibUi.UrlOpenParameters openParameters) {
    this(context, articles, quoteLevel, article, false, false, openParameters);
  }

  public PageBlockRelatedArticle (ViewController<?> context, TdApi.PageBlockRelatedArticles articles, int quoteLevel, TdApi.PageBlockRelatedArticle article, boolean isRichMessage, boolean isOutgoingBubble, @Nullable TdlibUi.UrlOpenParameters openParameters) {
    super(context, articles, quoteLevel);
    setRichMessage(isRichMessage, isOutgoingBubble);
    this.article = article;
    this.openParameters = openParameters;

    TextColorSet normalColorSet = isRichMessage ? (isOutgoingBubble ? TextColorSets.BubbleOut.NORMAL : TextColorSets.BubbleIn.NORMAL) : TextColorSets.InstantView.NORMAL;
    TextColorSet secondaryColorSet = isRichMessage ? (isOutgoingBubble ? TextColorSets.BubbleOut.LIGHT : TextColorSets.BubbleIn.LIGHT) : TextColorSets.InstantView.CAPTION;

    if (!StringUtils.isEmpty(article.title)) {
      title = new TextWrapper(article.title, PageBlockRichText.getParagraphProvider(), normalColorSet)
        .setMaxLines(3)
        .addTextFlags(Text.FLAG_ALL_BOLD | Text.FLAG_ARTICLE);
    }
    if (!StringUtils.isEmpty(article.description)) {
      description = new TextWrapper(article.description, PageBlockRichText.getCaptionProvider(), normalColorSet)
        .setMaxLines(3)
        .addTextFlags(Text.FLAG_ARTICLE);
    }
    String info;
    if (article.publishDate != 0 && !StringUtils.isEmptyOrBlank(article.author)) {
      info = Lang.getString(R.string.format_ivRelatedInfo, PageBlockRichText.buildAgo(context.tdlib(), article.publishDate), article.author);
    } else if (article.publishDate != 0) {
      info = PageBlockRichText.buildAgo(context.tdlib(), article.publishDate);
    } else if (!StringUtils.isEmptyOrBlank(article.author)) {
      info = article.author;
    } else {
      info = null;
    }
    if (!StringUtils.isEmpty(info)) {
      this.info = new TextWrapper(info, PageBlockRichText.getCaptionProvider(), secondaryColorSet);
    }
    if (article.photo != null) {
      if (article.photo.minithumbnail != null) {
        miniThumbnail = new ImageFileLocal(article.photo.minithumbnail);
        miniThumbnail.setScaleType(ImageFile.CENTER_CROP);
        miniThumbnail.setDecodeSquare(true);
      }
      TdApi.PhotoSize size = Td.findSmallest(article.photo.sizes);
      if (size != null) {
        preview = new ImageFile(context.tdlib(), size.photo);
        preview.setScaleType(ImageFile.CENTER_CROP);
        preview.setDecodeSquare(true);
        preview.setSize(Screen.dp(50f));
        if (Math.max(size.width, size.height) <= 320) {
          photo = new ImageFile(context.tdlib(), size.photo);
          photo.setScaleType(ImageFile.CENTER_CROP);
          photo.setDecodeSquare(true);
          photo.setSize(Screen.dp(50f));
        }
      }
    }
  }

  @Override
  public void requestPreview (DoubleImageReceiver receiver) {
    if (article.photo != null) {
      receiver.requestFile(miniThumbnail, preview);
    } else {
      receiver.clear();
    }
  }

  @Override
  public int getImageContentRadius () {
    return isRichMessage ? Screen.dp(8f) : Screen.dp(3f);
  }

  @Override
  public void requestImage (ImageReceiver receiver) {
    if (article.photo != null) {
      receiver.requestFile(photo);
    } else {
      receiver.clear();
    }
  }

  @Override
  public int getRelatedViewType () {
    return article.photo != null ? ListItem.TYPE_PAGE_BLOCK_MEDIA : ListItem.TYPE_PAGE_BLOCK;
  }

  @Override
  protected int computeHeight (View view, int width) {
    int availLineCount = 3;
    int horizontalOffset = isRichMessage ? 0 : Screen.dp(PageBlockRichText.TEXT_HORIZONTAL_OFFSET);
    int maxWidth = width - horizontalOffset * 2;
    if (article.photo != null) {
      maxWidth -= Screen.dp(50f) + Screen.dp(12f);
    }
    maxWidth = Math.max(1, maxWidth);
    if (title != null) {
      title.get(maxWidth);
      availLineCount -= title.getLineCount();
    }
    if (description != null) {
      description.setMaxLines(availLineCount);
      if (availLineCount > 0)
        description.get(maxWidth);
    }
    if (info != null) {
      info.get(maxWidth);
    }
    return Math.max(article.photo != null ? Screen.dp(SPACING_START) * 2 + Screen.dp(50f) : 0, getContentHeight() + getContentTop());
  }

  @Override
  public boolean handleTouchEvent (View view, MotionEvent e) {
    final Text.ClickCallback callback = getClickCallback();
    return (title != null && title.onTouchEvent(view, e, callback)) || (description != null && description.onTouchEvent(view, e, callback)) || (info != null && info.onTouchEvent(view, e, callback));
  }

  @Override
  protected int getContentTop () {
    return Screen.dp(SPACING_START);
  }

  @Override
  public boolean isClickable () {
    return !StringUtils.isEmpty(article.url);
  }

  @Override
  public boolean onClick (View view, boolean isLongPress) {
    if (StringUtils.isEmpty(article.url)) {
      return false;
    }
    TdlibUi.UrlOpenParameters params = new TdlibUi.UrlOpenParameters(openParameters).forceInstantView();
    if (params.tooltip == null && view != null) {
      params.tooltip = UI.getContext(view.getContext()).tooltipManager().builder(view, currentViews);
    }
    if (isLongPress) {
      context.tdlib().ui().openUrlOptions(context, article.url, params);
    } else {
      context.tdlib().ui().openUrl(context, article.url, params);
    }
    return true;
  }

  private static final float SPACING = 8f, SPACING_START = 12f;

  @Override
  protected int getContentHeight () {
    int totalHeight = 0;
    if (title != null) {
      totalHeight += title.getHeight() + Screen.dp(SPACING);
    }
    if (description != null && description.getMaxLines() > 0) {
      totalHeight += description.getHeight() + Screen.dp(SPACING);
    }
    if (info != null) {
      totalHeight += info.getHeight() + Screen.dp(SPACING);
    }
    if (totalHeight > 0) {
      totalHeight -= Screen.dp(SPACING);
    }
    totalHeight += Screen.dp(SPACING_START);
    return totalHeight;
  }

  @Override
  @Nullable
  public String getTextToCopy () {
    StringBuilder sb = new StringBuilder();
    if (title != null && !StringUtils.isEmpty(title.getText())) {
      sb.append(title.getText());
    }
    if (description != null && !StringUtils.isEmpty(description.getText())) {
      if (sb.length() > 0) sb.append('\n');
      sb.append(description.getText());
    }
    if (info != null && !StringUtils.isEmpty(info.getText())) {
      if (sb.length() > 0) sb.append('\n');
      sb.append(info.getText());
    }
    return sb.length() > 0 ? sb.toString() : null;
  }

  @Override
  protected <T extends View & DrawableProvider> void drawInternal (T view, Canvas c, Receiver preview, Receiver receiver, ComplexReceiver iconReceiver) {
    drawBubbleInternal(view, getDrawWidth(view), c, preview, receiver, iconReceiver);
  }

  @Override
  protected void drawBubbleInternal (@Nullable View view, int contentWidth, Canvas c, @Nullable Receiver preview, @Nullable Receiver receiver, @Nullable ComplexReceiver iconReceiver) {
    int horizontalOffset = isRichMessage ? 0 : Screen.dp(PageBlockRichText.TEXT_HORIZONTAL_OFFSET);
    int textX = horizontalOffset;
    int textY = Screen.dp(SPACING_START);
    if (title != null) {
      title.draw(c, textX, textY);
      textY += title.getHeight() + Screen.dp(SPACING);
    }
    if (description != null && description.getMaxLines() > 0) {
      description.draw(c, textX, textY);
      textY += description.getHeight() + Screen.dp(SPACING);
    }
    if (info != null) {
      info.draw(c, textX, textY);
    }

    if (article.photo != null && preview != null && receiver != null) {
      int left = contentWidth - horizontalOffset - Screen.dp(50f);
      int top = getContentTop();
      int right = contentWidth - horizontalOffset;
      int bottom = getContentTop() + Screen.dp(50f);
      int radius = getImageContentRadius();
      preview.setRadius(radius);
      receiver.setRadius(radius);
      if (receiver.needPlaceholder()) {
        preview.setBounds(left, top, right, bottom);
        if (preview.needPlaceholder()) {
          preview.drawPlaceholderRounded(c, radius);
        }
        preview.draw(c);
      }
      receiver.setBounds(left, top, right, bottom);
      receiver.draw(c);
    }
  }
}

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
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Shader;
import android.text.TextPaint;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.chat.MessageView;
import org.thunderdog.challegram.component.chat.MessagesManager;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.loader.ComplexReceiver;
import org.thunderdog.challegram.loader.DoubleImageReceiver;
import org.thunderdog.challegram.loader.ImageReceiver;
import org.thunderdog.challegram.loader.Receiver;
import org.thunderdog.challegram.loader.gif.GifReceiver;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.util.text.Text;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import me.vkryl.android.AnimatorUtils;
import me.vkryl.android.ViewUtils;
import me.vkryl.android.animator.BoolAnimator;
import me.vkryl.core.ColorUtils;
import me.vkryl.core.MathUtils;
import me.vkryl.core.StringUtils;
import me.vkryl.core.lambda.Destroyable;

public class TGMessageRichMessage extends TGMessage {
  public static final int PART_MAX_HEIGHT_DP = 900;
  public static final int SHOW_MORE_TOP_GAP_DP = 4;
  public static final int SHOW_MORE_HEIGHT_DP = 42;
  public static final int SHOW_MORE_BOTTOM_GAP_DP = 4;
  public static final int SHOW_MORE_RADIUS_DP = 8;
  public static final int SHOW_MORE_HORIZONTAL_INSET_DP = 24;
  public static final int GRADIENT_FADE_HEIGHT_DP = 32;

  private final List<BlockHolder> blockHolders = new ArrayList<>();
  private @Nullable TdApi.MessageRichMessage currentContent;
  private boolean isFull = true;
  private boolean locallyExpanded;
  private boolean needShowMore;
  private boolean needHeightClip;

  private int contentWidth;
  private int totalBlocksHeight;

  private final RectF showMoreRect = new RectF();
  private boolean showMorePressed;
  private final BoolAnimator showMorePressAnimator = new BoolAnimator(
    0,
    (id, factor, fraction, callee) -> invalidate(),
    AnimatorUtils.DECELERATE_INTERPOLATOR,
    180L
  );

  private @Nullable Paint fadePaint;
  private int lastFadeTop = Integer.MIN_VALUE;
  private int lastFadeBottom = Integer.MIN_VALUE;

  private @Nullable BlockHolder activeTouchHolder;
  private @Nullable BlockHolder pressedClickableHolder;
  private float clickableDownX;
  private float clickableDownY;
  private boolean requestingFullMessage;

  public TGMessageRichMessage (MessagesManager context, TdApi.Message msg, @Nullable TdApi.MessageRichMessage richMessage) {
    super(context, msg);
    this.currentContent = richMessage;
    parseBlocks(richMessage);
  }

  private void parseBlocks (@Nullable TdApi.MessageRichMessage messageContent) {
    destroyBlockHolders();
    this.activeTouchHolder = null;
    this.pressedClickableHolder = null;
    final TdApi.RichMessage richMessage = messageContent != null ? messageContent.message : null;
    this.isFull = richMessage == null || richMessage.isFull;
    final TdApi.PageBlock[] rawBlocks = richMessage != null ? richMessage.blocks : null;
    final List<PageBlock> parsed = (rawBlocks != null && rawBlocks.length > 0)
      ? PageBlock.parse(controller(), this, rawBlocks, isOutgoingBubble(), openParameters())
      : Collections.emptyList();
    for (PageBlock block : parsed) {
      if (block != null) {
        BlockHolder holder = new BlockHolder(block);
        blockHolders.add(holder);
        for (View view : currentViews) {
          block.attachToView(view);
        }
      }
    }
  }

  private void destroyBlockHolders () {
    for (BlockHolder holder : blockHolders) {
      holder.destroy();
    }
    blockHolders.clear();
  }

  @Override
  protected int getBubbleContentPadding () {
    return xBubblePadding + xBubblePaddingSmall;
  }

  private static boolean isBlockVisible (PageBlock block) {
    PageBlock parent = block.getDetails();
    while (parent != null) {
      if (parent instanceof PageBlockRichText && !((PageBlockRichText) parent).isDetailsOpened()) {
        return false;
      }
      parent = parent.getDetails();
    }
    return true;
  }

  @Override
  protected void buildContent (int maxWidth) {
    maxWidth = Math.max(maxWidth, computeBubbleTimePartWidth(false));
    this.contentWidth = maxWidth;

    int y = 0;
    for (BlockHolder holder : blockHolders) {
      if (!isBlockVisible(holder.block)) {
        holder.visible = false;
        holder.top = y;
        holder.height = 0;
        continue;
      }
      holder.visible = true;
      int blockHeight = holder.block.getHeight(null, maxWidth);
      holder.top = y;
      holder.height = blockHeight;
      y += blockHeight;
    }
    this.totalBlocksHeight = y;
    this.needShowMore = !isFull && !locallyExpanded;
    this.needHeightClip = this.needShowMore && totalBlocksHeight > Screen.dp(PART_MAX_HEIGHT_DP);
  }

  @Override
  protected int getContentWidth () {
    return Math.max(contentWidth, computeBubbleTimePartWidth(false));
  }

  @Override
  protected int getContentHeight () {
    final int visibleBlocksHeight = needHeightClip ? Screen.dp(PART_MAX_HEIGHT_DP) : totalBlocksHeight;
    if (needShowMore) {
      return visibleBlocksHeight + Screen.dp(SHOW_MORE_TOP_GAP_DP + SHOW_MORE_HEIGHT_DP + SHOW_MORE_BOTTOM_GAP_DP);
    }
    return totalBlocksHeight;
  }

  @Override
  protected int getBottomLineContentWidth () {
    return BOTTOM_LINE_EXPAND_HEIGHT;
  }

  @Override
  protected void drawContent (MessageView view, Canvas c, int startX, int startY, int maxWidth) {
    drawContent(view, c, startX, startY, maxWidth, null, null);
  }

  @Override
  protected void drawContent (MessageView view, Canvas c, int startX, int startY, int maxWidth, Receiver preview, Receiver receiver) {
    final int drawWidth = maxWidth > 0 ? maxWidth : contentWidth;
    if (drawWidth <= 0 || (blockHolders.isEmpty() && !needShowMore)) {
      showMoreRect.setEmpty();
      return;
    }

    final boolean showMore = needShowMore;
    final boolean clip = needHeightClip;
    final int visibleBlocksHeight = clip ? Screen.dp(PART_MAX_HEIGHT_DP) : totalBlocksHeight;
    int layerSave = -1;
    if (clip) {
      layerSave = c.saveLayer(startX, startY, startX + drawWidth, startY + visibleBlocksHeight, null);
    }
    if (!showMore) {
      showMoreRect.setEmpty();
    }

    for (BlockHolder holder : blockHolders) {
      if (!holder.visible || holder.height <= 0) {
        continue;
      }
      if (clip && holder.top >= visibleBlocksHeight) {
        break;
      }
      final int saveCount = Views.save(c);
      c.translate(startX, startY + holder.top);
      holder.block.draw(
        view,
        drawWidth,
        c,
        holder.previewReceiver,
        holder.getPrimaryMediaReceiver(),
        holder.iconReceiver
      );
      Views.restore(c, saveCount);
    }

    if (clip) {
      final int fadeHeight = Math.min(visibleBlocksHeight, Screen.dp(GRADIENT_FADE_HEIGHT_DP));
      if (fadeHeight > 0) {
        final int fadeTop = startY + visibleBlocksHeight - fadeHeight;
        final int fadeBottom = startY + visibleBlocksHeight;
        ensureFadePaint(fadeTop, fadeBottom);
        c.drawRect(startX, fadeTop, startX + drawWidth, fadeBottom, fadePaint);
      }
      c.restoreToCount(layerSave);
    }
    if (showMore) {
      drawShowMoreButton(c, startX, startY + visibleBlocksHeight, drawWidth);
    }
  }

  private void ensureFadePaint (int top, int bottom) {
    if (fadePaint == null) {
      fadePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
      fadePaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
    }
    if (lastFadeTop != top || lastFadeBottom != bottom) {
      fadePaint.setShader(new LinearGradient(
        0, top, 0, bottom,
        0x00000000, 0xFF000000,
        Shader.TileMode.CLAMP
      ));
      lastFadeTop = top;
      lastFadeBottom = bottom;
    }
  }

  private void drawShowMoreButton (Canvas c, int startX, int contentBottomY, int drawWidth) {
    final int buttonHeight = Screen.dp(SHOW_MORE_HEIGHT_DP);
    final int buttonWidth = Math.max(0, drawWidth - Screen.dp(SHOW_MORE_HORIZONTAL_INSET_DP));
    final float left = startX + (drawWidth - buttonWidth) / 2f;
    final float top = contentBottomY + Screen.dp(SHOW_MORE_TOP_GAP_DP);
    final float right = left + buttonWidth;
    final float bottom = top + buttonHeight;
    showMoreRect.set(left, top, right, bottom);

    final int accentColor = Theme.getColor(isOutgoingBubble() ? ColorId.bubbleOut_textLink : ColorId.bubbleIn_textLink);
    final float pressFactor = showMorePressAnimator.getFloatValue();
    final int bgColor = ColorUtils.alphaColor(MathUtils.fromTo(0.10f, 0.18f, pressFactor), accentColor);
    final float scale = 1f - 0.04f * pressFactor;
    final float radius = Screen.dp(SHOW_MORE_RADIUS_DP);

    final int saveCount = Views.save(c);
    if (scale != 1f) {
      c.scale(scale, scale, showMoreRect.centerX(), showMoreRect.centerY());
    }
    c.drawRoundRect(showMoreRect, radius, radius, Paints.fillingPaint(bgColor));

    final String label = Lang.getString(R.string.ShowMore);
    final TextPaint paint = Paints.getBoldPaint15(Text.needFakeBold(label));
    paint.setColor(accentColor);
    final float textWidth = paint.measureText(label);
    final float textX = showMoreRect.centerX() - textWidth / 2f;
    final float textY = showMoreRect.centerY() - (paint.ascent() + paint.descent()) / 2f;
    c.drawText(label, textX, textY, paint);
    Views.restore(c, saveCount);
  }

  @Override
  public void requestTextMedia (ComplexReceiver textMediaReceiver) {
    super.requestTextMedia(textMediaReceiver);
    for (BlockHolder holder : blockHolders) {
      holder.requestMedia();
    }
  }

  @Override
  public void autoDownloadContent (TdApi.ChatType type) {
    for (BlockHolder holder : blockHolders) {
      holder.block.autoDownloadContent();
    }
  }

  @Override
  protected void onMessageAttachedToView (@NonNull MessageView view, boolean attached) {
    for (BlockHolder holder : blockHolders) {
      if (attached) {
        holder.block.attachToView(view);
        holder.requestMedia();
        holder.attachReceivers();
      } else {
        holder.block.detachFromView(view);
        if (!currentViews.hasAnyTargetToInvalidate()) {
          holder.detachReceivers();
        }
      }
    }
  }

  @Override
  protected void onMessageContainerDestroyed () {
    destroyBlockHolders();
  }

  @Override
  public boolean isTouchInsideHorizontalScroll () {
    return activeTouchHolder != null && activeTouchHolder.block instanceof PageBlockTable
      && ((PageBlockTable) activeTouchHolder.block).canScrollHorizontally();
  }

  @Override
  public boolean onTouchEvent (MessageView view, MotionEvent e) {
    if (super.onTouchEvent(view, e)) {
      return true;
    }

    final int action = e.getActionMasked();
    final float x = e.getX();
    final float y = e.getY();

    if (needShowMore) {
      if (action == MotionEvent.ACTION_DOWN) {
        if (!showMoreRect.isEmpty() && showMoreRect.contains(x, y)) {
          showMorePressed = true;
          showMorePressAnimator.setValue(true, true);
          return true;
        }
      } else if (showMorePressed) {
        if (action == MotionEvent.ACTION_MOVE) {
          boolean inside = !showMoreRect.isEmpty() && showMoreRect.contains(x, y);
          showMorePressAnimator.setValue(inside, true);
          return true;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
          boolean hit = action == MotionEvent.ACTION_UP && !showMoreRect.isEmpty() && showMoreRect.contains(x, y);
          showMorePressed = false;
          showMorePressAnimator.setValue(false, true);
          if (hit) {
            if (view != null) {
              view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
            }
            onShowMoreClick();
          }
          return true;
        }
      }
    }

    final int startX = getContentX();
    final int startY = getContentY();

    if (action == MotionEvent.ACTION_DOWN) {
      activeTouchHolder = null;
      pressedClickableHolder = null;
      final int visibleHeight = needHeightClip ? Screen.dp(PART_MAX_HEIGHT_DP) : totalBlocksHeight;
      if (x < startX || x > startX + getContentWidth() || y < startY || y >= startY + visibleHeight) {
        return false;
      }
      final float localY = y - startY;
      for (BlockHolder holder : blockHolders) {
        if (!holder.visible || holder.height <= 0) {
          continue;
        }
        if (localY >= holder.top && localY < holder.top + holder.height) {
          e.offsetLocation(-startX, -(startY + holder.top));
          final boolean handled;
          try {
            handled = holder.block.onTouchEvent(view, e);
          } finally {
            e.offsetLocation(startX, startY + holder.top);
          }
          if (handled) {
            activeTouchHolder = holder;
            return true;
          }
          if (holder.block.isClickable()) {
            pressedClickableHolder = holder;
            clickableDownX = x;
            clickableDownY = y;
            return true;
          }
          break;
        }
      }
      return false;
    }

    if (pressedClickableHolder != null) {
      final BlockHolder holder = pressedClickableHolder;
      final int visibleHeight = needHeightClip ? Screen.dp(PART_MAX_HEIGHT_DP) : totalBlocksHeight;
      final float blockBottom = Math.min(holder.top + holder.height, visibleHeight);
      final boolean insideBounds = x >= startX && x <= startX + getContentWidth()
        && y >= startY + holder.top && y < startY + blockBottom;
      if (action == MotionEvent.ACTION_MOVE) {
        final float touchSlop = view != null
          ? ViewConfiguration.get(view.getContext()).getScaledTouchSlop()
          : Screen.getTouchSlop();
        if (!insideBounds || Math.abs(x - clickableDownX) > touchSlop || Math.abs(y - clickableDownY) > touchSlop) {
          pressedClickableHolder = null;
          return false;
        }
        return true;
      }
      pressedClickableHolder = null;
      if (action == MotionEvent.ACTION_UP && insideBounds) {
        if (holder.block instanceof PageBlockRichText && holder.block.getOriginalBlock() instanceof TdApi.PageBlockDetails) {
          ((PageBlockRichText) holder.block).toggleDetailsOpened();
          if (view != null) {
            ViewUtils.onClick(view);
          }
          if (rebuildContent()) {
            requestLayout();
          } else {
            invalidate();
          }
          invalidateContent(this);
          return true;
        }
        final boolean clicked = holder.block.onClick(view, false);
        if (clicked && contentWidth > 0 && holder.block.getHeight(view, contentWidth) != holder.height) {
          if (rebuildContent()) {
            requestLayout();
          } else {
            invalidate();
          }
          invalidateContent(this);
        }
        return true;
      }
      return action == MotionEvent.ACTION_CANCEL;
    }

    if (activeTouchHolder != null) {
      final BlockHolder holder = activeTouchHolder;
      e.offsetLocation(-startX, -(startY + holder.top));
      final boolean handled;
      try {
        handled = holder.block.onTouchEvent(view, e);
      } finally {
        e.offsetLocation(startX, startY + holder.top);
      }
      if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
        activeTouchHolder = null;
      }
      return handled;
    }

    return false;
  }

  private void onShowMoreClick () {
    if (locallyExpanded) {
      return;
    }
    locallyExpanded = true;
    if (!isFull && !requestingFullMessage && msg.chatId != 0 && msg.id > 0 && isRealMessage()) {
      requestingFullMessage = true;
      tdlib.client().send(new TdApi.GetMessage(msg.chatId, msg.id), result -> {
        if (result.getConstructor() == TdApi.Message.CONSTRUCTOR) {
          TdApi.Message fullMessage = (TdApi.Message) result;
          if (fullMessage.content != null && fullMessage.content.getConstructor() == TdApi.MessageRichMessage.CONSTRUCTOR) {
            final TdApi.MessageRichMessage fetched = (TdApi.MessageRichMessage) fullMessage.content;
            final boolean fetchedIsFull = fetched.message == null || fetched.message.isFull;
            runOnUiThreadOptional(() -> {
              requestingFullMessage = false;
              if (fetchedIsFull) {
                updateMessageContent(msg, fullMessage.content, true);
              }
            });
            return;
          }
        }
        runOnUiThreadOptional(() -> requestingFullMessage = false);
      });
    }
    if (rebuildContent()) {
      requestLayout();
    } else {
      invalidate();
    }
    invalidateContent(this);
  }

  @Override
  public boolean performLongPress (View view, float x, float y) {
    final boolean res = super.performLongPress(view, x, y);
    pressedClickableHolder = null;
    if (showMorePressed) {
      showMorePressed = false;
      showMorePressAnimator.setValue(false, true);
    }
    if (activeTouchHolder != null) {
      if (!activeTouchHolder.block.isHorizontalDragActive()) {
        MotionEvent cancel = MotionEvent.obtain(0, 0, MotionEvent.ACTION_CANCEL, 0, 0, 0);
        try {
          activeTouchHolder.block.onTouchEvent(view, cancel);
        } finally {
          cancel.recycle();
        }
        activeTouchHolder = null;
      }
    }
    return res;
  }

  @Override
  protected boolean isSupportedMessageContent (TdApi.Message message, TdApi.MessageContent messageContent) {
    return messageContent != null && messageContent.getConstructor() == TdApi.MessageRichMessage.CONSTRUCTOR;
  }

  @Override
  protected boolean updateMessageContent (TdApi.Message message, TdApi.MessageContent newContent, boolean isBottomMessage) {
    if (newContent == null || newContent.getConstructor() != TdApi.MessageRichMessage.CONSTRUCTOR) {
      return false;
    }
    final TdApi.MessageRichMessage newRichMessage = (TdApi.MessageRichMessage) newContent;
    final boolean newIsFull = newRichMessage.message == null || newRichMessage.message.isFull;
    if (!newIsFull) {
      this.locallyExpanded = false;
    }
    this.msg.content = newContent;
    this.currentContent = newRichMessage;
    parseBlocks(this.currentContent);
    if (rebuildContent()) {
      requestLayout();
    }
    invalidateContent(this);
    invalidateTextMediaReceiver();
    invalidate();
    return true;
  }

  @Nullable
  public String getTextToCopy () {
    StringBuilder sb = new StringBuilder();
    for (BlockHolder holder : blockHolders) {
      String part = holder.block.getTextToCopy();
      if (!StringUtils.isEmpty(part)) {
        if (sb.length() > 0) {
          sb.append("\n\n");
        }
        sb.append(part);
      }
    }
    if (sb.length() > 0) {
      return sb.toString();
    }
    if (currentContent != null && currentContent.message != null) {
      String fallback = TD.getRichMessageText(currentContent.message);
      if (!StringUtils.isEmpty(fallback)) {
        return fallback;
      }
    }
    return null;
  }

  private final class BlockHolder {
    final PageBlock block;
    boolean visible = true;
    int top;
    int height;

    @Nullable ComplexReceiver iconReceiver;
    @Nullable DoubleImageReceiver previewReceiver;
    @Nullable ImageReceiver imageReceiver;
    @Nullable GifReceiver gifReceiver;
    boolean mediaRequested;

    BlockHolder (PageBlock block) {
      this.block = block;
    }

    void requestMedia () {
      if (iconReceiver == null) {
        iconReceiver = new ComplexReceiver().setUpdateListener((receiver, key) -> currentViews.invalidate());
      }
      if (block instanceof PageBlockMedia) {
        if (previewReceiver == null) {
          previewReceiver = new DoubleImageReceiver(null, Screen.dp(12f)).setUpdateListener(receiver -> currentViews.invalidate());
        }
        if (imageReceiver == null) {
          imageReceiver = new ImageReceiver(null, Screen.dp(12f)).setUpdateListener(receiver -> currentViews.invalidate());
        }
        if (gifReceiver == null) {
          gifReceiver = new GifReceiver(null).setUpdateListener(receiver -> currentViews.invalidate());
        }
        block.requestPreview(previewReceiver);
        block.requestImage(imageReceiver);
        block.requestGif(gifReceiver);
        block.requestFiles(iconReceiver, false);
      } else {
        block.requestIcons(iconReceiver);
        block.requestFiles(iconReceiver, false);
        if (block instanceof PageBlockRelatedArticle || block instanceof PageBlockRichText) {
          if (previewReceiver == null) {
            previewReceiver = new DoubleImageReceiver(null, 0).setUpdateListener(receiver -> currentViews.invalidate());
          }
          if (imageReceiver == null) {
            imageReceiver = new ImageReceiver(null, 0).setUpdateListener(receiver -> currentViews.invalidate());
          }
          block.requestPreview(previewReceiver);
          block.requestImage(imageReceiver);
        }
      }
      mediaRequested = true;
      if (currentViews.hasAnyTargetToInvalidate()) {
        attachReceivers();
      }
    }

    @Nullable
    Receiver getPrimaryMediaReceiver () {
      if (gifReceiver != null && !gifReceiver.isEmpty()) {
        return gifReceiver;
      }
      return imageReceiver;
    }

    void attachReceivers () {
      if (iconReceiver != null) {
        iconReceiver.attach();
      }
      if (previewReceiver != null) {
        previewReceiver.attach();
      }
      if (imageReceiver != null) {
        imageReceiver.attach();
      }
      if (gifReceiver != null) {
        gifReceiver.attach();
      }
    }

    void detachReceivers () {
      if (iconReceiver != null) {
        iconReceiver.detach();
      }
      if (previewReceiver != null) {
        previewReceiver.detach();
      }
      if (imageReceiver != null) {
        imageReceiver.detach();
      }
      if (gifReceiver != null) {
        gifReceiver.detach();
      }
    }

    void destroy () {
      if (iconReceiver != null) {
        iconReceiver.performDestroy();
        iconReceiver = null;
      }
      if (previewReceiver != null) {
        previewReceiver.destroy();
        previewReceiver = null;
      }
      if (imageReceiver != null) {
        imageReceiver.destroy();
        imageReceiver = null;
      }
      if (gifReceiver != null) {
        gifReceiver.destroy();
        gifReceiver = null;
      }
      if (block instanceof Destroyable) {
        ((Destroyable) block).performDestroy();
      }
    }
  }
}

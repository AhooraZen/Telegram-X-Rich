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
 * File created on 08/11/2016
 */
package org.thunderdog.challegram.data;

import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.view.MotionEvent;
import android.view.View;

import android.widget.Toast;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.collection.SparseArrayCompat;

import org.drinkless.tdlib.Client;
import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.U;
import org.thunderdog.challegram.component.chat.MessageView;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.emoji.Emoji;
import org.thunderdog.challegram.loader.ComplexReceiver;
import org.thunderdog.challegram.loader.DoubleImageReceiver;
import org.thunderdog.challegram.loader.ImageFile;
import org.thunderdog.challegram.loader.ImageReceiver;
import org.thunderdog.challegram.loader.Receiver;
import org.thunderdog.challegram.loader.gif.GifFile;
import org.thunderdog.challegram.loader.gif.GifReceiver;
import org.thunderdog.challegram.navigation.SettingsWrapBuilder;
import org.thunderdog.challegram.navigation.TooltipOverlayView;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.support.ViewSupport;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibEmojiManager;
import org.thunderdog.challegram.telegram.TdlibThread;
import org.thunderdog.challegram.telegram.TdlibUi;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Icons;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.ui.MessagesController;
import org.thunderdog.challegram.util.CustomTypefaceSpan;
import org.thunderdog.challegram.util.DrawableProvider;
import org.thunderdog.challegram.util.EmojiString;
import org.thunderdog.challegram.util.text.Text;
import org.thunderdog.challegram.util.text.TextMedia;
import org.thunderdog.challegram.widget.CheckBoxView;
import org.thunderdog.challegram.widget.ProgressComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

import me.vkryl.android.AnimatorUtils;
import me.vkryl.android.ViewUtils;
import me.vkryl.android.animator.FactorAnimator;
import me.vkryl.android.util.ViewProvider;
import me.vkryl.core.ColorUtils;
import me.vkryl.core.CurrencyUtils;
import me.vkryl.core.StringUtils;
import me.vkryl.core.lambda.CancellableRunnable;
import me.vkryl.core.lambda.RunnableData;
import tgx.td.Td;

public class TGInlineKeyboard {
  private static final float CURRENCY_TEXT_SIZE_DP = 10f;
  private static final float BUTTON_TEXT_SIZE_DP = 14f;

  private final @NonNull TGMessage context;
  private final @NonNull TGMessage parent;
  private final RectF rounder;

  private ViewProvider viewProvider;
  private int maxWidth;
  private @Nullable TdApi.ReplyMarkupInlineKeyboard keyboard;
  private long messageId;

  private final ArrayList<Button> buttons;

  public interface ClickListener {
    void onClick (View view, TGInlineKeyboard keyboard, Button button);
    default boolean onLongClick (View view, TGInlineKeyboard keyboard, Button button) { return false; }
  }

  public TGInlineKeyboard (@NonNull TGMessage parent, boolean owned) {
    this.context = parent;
    this.parent = parent; //  owned ? parent : null;
    this.buttons = new ArrayList<>();
    this.rounder = new RectF();
  }

  public void clear () {
    this.keyboard = null;
    this.messageId = 0;
    for (int i = 0; i < buttons.size(); i++) {
      buttons.get(i).clearCustomEmoji();
    }
  }

  public void requestMedia (@Nullable ComplexReceiver textMediaReceiver) {
    if (textMediaReceiver == null) {
      return;
    }
    if (isCustom || keyboard == null || buttons.isEmpty()) {
      textMediaReceiver.clearReceiversRange(Long.MIN_VALUE, 0);
      return;
    }
    final int count = buttons.size();
    for (int i = 0; i < count; i++) {
      buttons.get(i).requestMedia(textMediaReceiver, -(i + 1L));
    }
    textMediaReceiver.clearReceiversRange(Long.MIN_VALUE, -((long) count));
  }

  public void updateMessageId (long oldMessageId, long newMessageId) {
    if (this.messageId == oldMessageId) {
      this.messageId = newMessageId;
    }
  }

  public void set (long replyMarkupMessageId, @NonNull TdApi.ReplyMarkupInlineKeyboard keyboard, int contentWidth, int contentMaxWidth) {
    this.keyboard = keyboard;
    this.messageId = replyMarkupMessageId;
    int realMaxWidth = Math.max(contentWidth, findMaxColumnCount(keyboard.rows) * getSmallestDesiredWidth());
    this.maxWidth = Math.min(contentMaxWidth, Math.max(context.useBubbles() ? Screen.dp(40f) : Screen.dp(200f), realMaxWidth));
    buildLayout(maxWidth, contentMaxWidth);
  }

  private boolean isCustom, disableCustomPadding;

  public void setCustom (int iconRes, String text, int maxWidth, boolean disableCustomPadding, ClickListener listener) {
    this.maxWidth = maxWidth;
    this.isCustom = true;
    this.disableCustomPadding = disableCustomPadding;

    Button button = new Button(this, parent, text.toUpperCase(Locale.ROOT), iconRes, maxWidth - getButtonPadding() * 2);
    button.setClickListener(listener);
    button.setViewProvider(viewProvider);

    this.buttons.clear();
    this.buttons.add(button);
  }

  public boolean clickFirstButton (View view) {
    if (buttons.size() > 0) {
      buttons.get(0).performClick(view);
      return true;
    }
    return false;
  }

  public Button firstButton () {
    return buttons.get(0);
  }

  public void openGame (View view) {
    if (buttons.size() > 0) {
      TdApi.InlineKeyboardButtonType type = buttons.get(0).type;
      if (type != null && type.getConstructor() == TdApi.InlineKeyboardButtonTypeCallbackGame.CONSTRUCTOR) {
        buttons.get(0).performClick(view);
      }
    }
  }

  public void setViewProvider (ViewProvider viewProvider) {
    this.viewProvider = viewProvider;
    for (Button button : buttons) {
      button.setViewProvider(viewProvider);
    }
  }

  private static int findMaxColumnCount (TdApi.InlineKeyboardButton[][] rows) {
    int max = -1;
    for (TdApi.InlineKeyboardButton[] row : rows) {
      if (row.length > max) {
        max = row.length;
      }
    }
    return max;
  }

  public static int getButtonHeight () {
    return Screen.dp(39f);
  }

  public static int getButtonSpacing () {
    return Screen.dp(4f);
  }

  private static int getButtonPadding () {
    return Screen.dp(4f);
  }

  private static int getStrokePadding () {
    return Math.round(Paints.getInlineButtonOuterPaint().getStrokeWidth() * .5f);
  }

  private int getSmallestDesiredWidth () {
    return getButtonPadding() * 4;
  }

  public int getWidth () {
    return maxWidth;
  }

  public int getHeight () {
    return keyboard != null ? keyboard.rows.length * getButtonHeight() + (keyboard.rows.length - 1) * getButtonSpacing() : 0;
  }

  public boolean isEmpty () {
    return keyboard == null;
  }

  private void buildLayout (int maxWidth, int retryWidth) {
    if (keyboard == null) {
      return;
    }

    this.maxWidth = maxWidth;

    final int buttonSpacing = getButtonSpacing();
    final int buttonPadding = getButtonPadding();
    float preferredMinWidth = 0f;

    int buttonCount = 0;
    final int preparedButtonCount = buttons.size();
    int buttonTextPadding = Screen.dp(12f);
    for (TdApi.InlineKeyboardButton[] row : keyboard.rows) {
      final int buttonWidth = (maxWidth - buttonSpacing * (row.length - 1)) / row.length;
      final int textWidth = Math.max(0, buttonWidth - buttonPadding * 2);
      for (TdApi.InlineKeyboardButton rawButton : row) {
        Button button;
        if (buttonCount >= preparedButtonCount) {
          button = new Button(this, parent, rawButton, textWidth);
          button.setViewProvider(viewProvider);
          buttons.add(button);
        } else {
          button = buttons.get(buttonCount);
          button.set(rawButton, textWidth);
        }
        float minWidth = button.getPreferredMinWidth();
        if (minWidth != 0) {
          preferredMinWidth = Math.max(preferredMinWidth, (minWidth + buttonPadding * 2) * row.length + buttonSpacing * (row.length - 1));
        }
        int minButtonWidth = button.wrapper.getMaxLineWidth() + buttonTextPadding * 2 + button.iconStride;
        if (buttonWidth < minButtonWidth) {
          preferredMinWidth = Math.max(preferredMinWidth, minButtonWidth * row.length + buttonSpacing * (row.length - 1));
        }
        buttonCount++;
      }
    }
    if (buttonCount < buttons.size()) {
      for (int i = buttons.size() - 1; i >= buttonCount; i--) {
        buttons.remove(i).clearCustomEmoji();
      }
    }

    if (retryWidth != 0 && retryWidth > maxWidth && preferredMinWidth > maxWidth) {
      buildLayout((int) Math.min(preferredMinWidth, retryWidth), 0);
    }
  }

  private int lastStartX, lastStartY;

  public void draw (MessageView view, Canvas c, int startX, int startY) {
    draw(view, c, startX, startY, view != null ? view.getTextMediaReceiver() : null);
  }

  public void draw (MessageView view, Canvas c, int startX, int startY, @Nullable ComplexReceiver textMediaReceiver) {
    this.lastStartX = startX;
    this.lastStartY = startY;

    final int buttonHeight = getButtonHeight();
    final int buttonSpacing = getButtonSpacing();
    final int strokePadding = getStrokePadding();

    if (isCustom) {
      buttons.get(0).draw(view, c, startX, startY, maxWidth, buttonHeight, disableCustomPadding ? 0 : strokePadding, rounder, 0, 0, textMediaReceiver, -1L);
      return;
    }

    if (keyboard == null) {
      return;
    }

    int buttonRow = 0;
    int buttonIndex = 0;
    int cy = startY;
    for (TdApi.InlineKeyboardButton[] row : keyboard.rows) {
      int cx = startX;
      int buttonWidth = (maxWidth - buttonSpacing * (row.length - 1)) / row.length;
      int buttonColumn = 0;
      for (TdApi.InlineKeyboardButton ignored : row) {
        final Button button = buttons.get(buttonIndex);
        button.draw(view, c, cx, cy, buttonWidth, buttonHeight, strokePadding, rounder, buttonRow, buttonColumn, textMediaReceiver, -(buttonIndex + 1L));
        cx += buttonWidth + buttonSpacing;
        buttonIndex++;
        buttonColumn++;
      }
      cy += buttonSpacing + buttonHeight;
      buttonRow++;
    }
  }

  // Touch events

  private int activeIndex = -1;
  private int activeMaxWidth, activeX, activeY;

  public boolean onTouchEvent (View view, MotionEvent e) {
    if (buttons.isEmpty()) {
      return false;
    }

    int x = Math.round(e.getX() - lastStartX);
    int y = Math.round(e.getY() - lastStartY);

    if (e.getAction() == MotionEvent.ACTION_DOWN) {
      activeIndex = findButtonByPosition(x, y);
      activeMaxWidth = maxWidth;
    }

    if (activeIndex != -1 && activeMaxWidth != maxWidth) {
      findXYForButton(activeIndex);
    }

    boolean result = activeIndex != -1 && activeIndex >= 0 && activeIndex < buttons.size() && buttons.get(activeIndex).onTouchEvent(view, e, Math.round(x - activeX), Math.round(y - activeY));
    if (activeIndex != -1 && (e.getAction() == MotionEvent.ACTION_CANCEL || e.getAction() == MotionEvent.ACTION_UP)) {
      activeIndex = -1;
    }
    return result;
  }

  public boolean performLongPress (View view) {
    boolean result = false;
    for (Button button : buttons) {
      if (button.performLongPress(view)) {
        result = true;
      }
    }
    return result;
  }

  private void findXYForButton (int index) {
    if (keyboard == null || index < 0 || index >= buttons.size()) {
      return;
    }

    final int buttonSpacing = getButtonSpacing();
    final int buttonHeight = getButtonHeight();
    int cy = 0;

    int i = 0;
    for (TdApi.InlineKeyboardButton[] row : keyboard.rows) {
      final int buttonWidth = (maxWidth - buttonSpacing * (row.length - 1)) / row.length;
      int cx = 0;
      for (TdApi.InlineKeyboardButton ignored : row) {
        if (i++ == index) {
          activeX = cx;
          activeY = cy;
          break;
        }
        cx += buttonWidth + buttonSpacing;
      }
      cy += buttonHeight + buttonSpacing;
    }

    activeX = -1;
    activeY = -1;
  }

  private int findButtonByPosition (int x, int y) {
    final int buttonSpacing = getButtonSpacing();
    final int buttonHeight = getButtonHeight();

    if (isCustom) {
      if (!buttons.isEmpty() && x >= 0 && x <= maxWidth && y >= 0 && y <= buttonHeight) {
        return 0;
      }
      return -1;
    }

    if (keyboard == null || x < 0 || y < 0) {
      return -1;
    }

    int cy = 0;
    int index = 0;

    for (TdApi.InlineKeyboardButton[] row : keyboard.rows) {
      if (y < cy) {
        return -1;
      }
      if (y > cy + buttonHeight) {
        cy += buttonHeight + buttonSpacing;
        index += row.length;
        continue;
      }

      final int buttonWidth = (maxWidth - buttonSpacing * (row.length - 1)) / row.length;
      int cx = 0;
      for (TdApi.InlineKeyboardButton ignored : row) {
        if (x < cx) {
          return -1;
        }
        if (x > cx + buttonWidth) {
          cx += buttonWidth + buttonSpacing;
          index++;
          continue;
        }
        activeX = cx;
        activeY = cy;
        return index;
      }

      return -1;
    }

    return -1;
  }

  // Button

  private static String cleanButtonText (String in) {
    int i = in.indexOf('\n');
    if (i != -1) {
      i = in.indexOf('\n', i + 1);
      if (i != -1) {
        return in.substring(0, i) + ' ' + in.substring(i + 1).replace('\n', ' ');
      }
    }
    return in;
  }

  public interface InlineButtonActionDelegate {
    default void makeActive () {}
    default void makeInactive () {}
    default void showProgressDelayed () {}
    default void showProgressImmediately () {}
    default int getContextId () { return 0; }
    default void setActionBlocked (boolean blocked) {}
    default void getTargetBounds (@NonNull Rect outRect) { outRect.setEmpty(); }
    default void onTooltipBuild (@NonNull TooltipOverlayView.TooltipInfo tooltip) {}
    default @Nullable ViewProvider getViewProvider () { return null; }
    default @NonNull TdlibUi.UrlOpenParameters createOpenParameters () { return new TdlibUi.UrlOpenParameters(); }
    default boolean isDestroyed () { return false; }
  }

  private static final long ACTION_ANIMATION_DURATION = 180L;

  private static TdlibUi.UrlOpenParameters createOpenParameters (ViewController<?> controller, View view, @Nullable InlineButtonActionDelegate delegate, int contextId) {
    TdlibUi.UrlOpenParameters params = delegate != null ? delegate.createOpenParameters() : new TdlibUi.UrlOpenParameters();
    if (delegate == null || delegate.getContextId() == contextId) {
      params.tooltip(createTooltipBuilder(controller, view, delegate));
    }
    return params;
  }

  private static TooltipOverlayView.TooltipBuilder createTooltipBuilder (ViewController<?> controller, View view, @Nullable InlineButtonActionDelegate delegate) {
    ViewProvider viewProvider = delegate != null ? delegate.getViewProvider() : null;
    return controller.context().tooltipManager().builder(view, viewProvider)
      .controller(controller)
      .onBuild(tooltip -> {
        if (delegate != null) {
          delegate.onTooltipBuild(tooltip);
        }
      })
      .locate((targetView, outRect) -> {
        if (delegate != null) {
          delegate.getTargetBounds(outRect);
        } else if (view != null) {
          outRect.set(0, 0, view.getWidth(), view.getHeight());
        }
      });
  }

  private static void showActionTooltip (ViewController<?> controller, Tdlib tdlib, View view, @Nullable InlineButtonActionDelegate delegate, int stringRes) {
    if (view != null) {
      createTooltipBuilder(controller, view, delegate).show(tdlib, Lang.getString(stringRes)).hideDelayed();
    } else {
      UI.showToast(stringRes, Toast.LENGTH_SHORT);
    }
  }

  private static void openActionUrl (ViewController<?> controller, Tdlib tdlib, View view, @Nullable InlineButtonActionDelegate delegate, int contextId, String url, boolean needVerify) {
    tdlib.ui().openUrl(controller, url, createOpenParameters(controller, view, delegate, contextId).requireOpenPrompt(needVerify));
  }

  private static @Nullable MessagesController resolveMessagesController (ViewController<?> controller) {
    if (controller instanceof MessagesController) {
      return (MessagesController) controller;
    }
    ViewController<?> current = controller.context().navigation().getCurrentStackItem();
    return current instanceof MessagesController ? (MessagesController) current : null;
  }

  public static void performInlineButtonAction (ViewController<?> controller, Tdlib tdlib, View view, @Nullable TdApi.Message message, TdApi.InlineKeyboardButtonType type, boolean needVerify, @Nullable InlineButtonActionDelegate delegate) {
    if (controller == null || tdlib == null || type == null) {
      return;
    }

    if (message != null && message.schedulingState != null && type.getConstructor() != TdApi.InlineKeyboardButtonTypeUrl.CONSTRUCTOR) {
      showActionTooltip(controller, tdlib, view, delegate, R.string.ErrorScheduled);
      return;
    }

    final int currentContextId = delegate != null ? delegate.getContextId() : 0;

    switch (type.getConstructor()) {
      case TdApi.InlineKeyboardButtonTypeCopyText.CONSTRUCTOR: {
        String copyText = ((TdApi.InlineKeyboardButtonTypeCopyText) type).text;
        if (copyText != null) {
          UI.copyText(copyText, R.string.CopiedText);
        }
        break;
      }
      case TdApi.InlineKeyboardButtonTypeBuy.CONSTRUCTOR:
      case TdApi.InlineKeyboardButtonTypeWebApp.CONSTRUCTOR:
        break;

      case TdApi.InlineKeyboardButtonTypeCallbackWithPassword.CONSTRUCTOR: {
        if (message == null) {
          break;
        }
        final TdApi.InlineKeyboardButtonTypeCallbackWithPassword callbackWithPassword = (TdApi.InlineKeyboardButtonTypeCallbackWithPassword) type;
        final byte[] data = callbackWithPassword.data;
        final long chatId = message.chatId;
        final long msgId = message.id;
        final MessagesController messagesController = resolveMessagesController(controller);
        final boolean isBotTransfer = Td.isBotOwnershipTransfer(callbackWithPassword) && tdlib.isBotFatherChat(chatId);

        if (delegate != null) {
          delegate.makeActive();
          delegate.showProgressDelayed();
        }

        RunnableData<CharSequence> act = alertText -> {
          tdlib.ui().requestTransferOwnership(messagesController, alertText, new TdlibUi.OwnershipTransferListener() {
            @Override
            public void onOwnershipTransferAbilityChecked (TdApi.Object result) {
              if (delegate != null && currentContextId == delegate.getContextId()) {
                delegate.makeInactive();
              }
            }

            @Override
            public void onOwnershipTransferConfirmed (String password) {
              if (delegate != null && currentContextId == delegate.getContextId()) {
                delegate.makeActive();
                delegate.showProgressImmediately();
              }
              tdlib.send(
                new TdApi.GetCallbackQueryAnswer(chatId, msgId, new TdApi.CallbackQueryPayloadDataWithPassword(password, data)),
                getAnswerCallbackStatic(controller, tdlib, view, message, delegate, currentContextId, false)
              );
            }
          });
        };

        if (isBotTransfer) {
          TD.BotTransferInfo transferInfo = TD.parseBotTransferInfo(callbackWithPassword);
          if (transferInfo != null) {
            AtomicInteger remaining = new AtomicInteger(2);
            Client.ResultHandler handler = ignored -> {
              if (remaining.decrementAndGet() == 0) {
                TdApi.User botUser = tdlib.cache().user(transferInfo.botUserId);
                TdApi.User targetUser = tdlib.cache().user(transferInfo.targetOwnerUserId);

                tdlib.ui().post(() -> {
                  if (delegate == null || currentContextId == delegate.getContextId()) {
                    CharSequence alertText;
                    if (botUser != null && targetUser != null) {
                      alertText = Lang.getMarkdownString(messagesController,
                        R.string.TransferOwnershipAlertBotName,
                        (target, argStart, argEnd, argIndex, needFakeBold) -> Lang.newUserSpan(controller, argIndex == 0 ? transferInfo.botUserId : transferInfo.targetOwnerUserId),
                        tdlib.cache().userName(transferInfo.botUserId),
                        tdlib.cache().userName(transferInfo.targetOwnerUserId)
                      );
                    } else {
                      alertText = Lang.getMarkdownString(messagesController,
                        R.string.TransferOwnershipAlertBot
                      );
                    }
                    act.runWithData(alertText);
                  }
                });
              }
            };
            tdlib.client().send(new TdApi.GetUser(transferInfo.botUserId), handler);
            tdlib.client().send(new TdApi.GetUser(transferInfo.targetOwnerUserId), handler);
          } else {
            act.runWithData(Lang.getMarkdownString(messagesController,
              R.string.TransferOwnershipAlertBot
            ));
          }
        } else {
          act.runWithData(Lang.getMarkdownString(messagesController,
            R.string.TransferOwnershipAlertUnknown
          ));
        }
        break;
      }
      case TdApi.InlineKeyboardButtonTypeCallback.CONSTRUCTOR: {
        if (message == null) {
          break;
        }
        if (delegate != null) {
          delegate.makeActive();
          delegate.showProgressDelayed();
        }
        final byte[] data = ((TdApi.InlineKeyboardButtonTypeCallback) type).data;
        tdlib.send(
          new TdApi.GetCallbackQueryAnswer(message.chatId, message.id, new TdApi.CallbackQueryPayloadData(data)),
          getAnswerCallbackStatic(controller, tdlib, view, message, delegate, currentContextId, false)
        );
        break;
      }
      case TdApi.InlineKeyboardButtonTypeCallbackGame.CONSTRUCTOR: {
        if (message == null || !Td.isGame(message.content)) {
          break;
        }
        TdApi.MessageGame game = (TdApi.MessageGame) message.content;
        final String data = game.game.shortName;
        MessagesController messagesController = resolveMessagesController(controller);
        if (messagesController != null && !(view != null ? messagesController.callNonAnonymousProtection(message.id + game.game.id, view, (targetView, outRect) -> {
          if (delegate != null) {
            delegate.getTargetBounds(outRect);
          } else {
            outRect.set(0, 0, view.getWidth(), view.getHeight());
          }
        }) : messagesController.callNonAnonymousProtection(message.id + game.game.id, (TooltipOverlayView.TooltipBuilder) null))) {
          break;
        }
        if (delegate != null) {
          delegate.makeActive();
          delegate.showProgressDelayed();
        }
        tdlib.send(
          new TdApi.GetCallbackQueryAnswer(message.chatId, message.id, new TdApi.CallbackQueryPayloadGame(data)),
          getAnswerCallbackStatic(controller, tdlib, view, message, delegate, currentContextId, true)
        );
        break;
      }
      case TdApi.InlineKeyboardButtonTypeUser.CONSTRUCTOR: {
        final TdApi.InlineKeyboardButtonTypeUser user = (TdApi.InlineKeyboardButtonTypeUser) type;
        tdlib.ui().openPrivateProfile(controller, user.userId, createOpenParameters(controller, view, delegate, currentContextId));
        break;
      }
      case TdApi.InlineKeyboardButtonTypeSwitchInline.CONSTRUCTOR: {
        if (message == null) {
          break;
        }
        final TdApi.InlineKeyboardButtonTypeSwitchInline switchInline = (TdApi.InlineKeyboardButtonTypeSwitchInline) type;
        Runnable act = () -> {
          if (delegate != null) {
            delegate.setActionBlocked(false);
          }
          ViewController<?> c = controller.context().navigation().getCurrentStackItem();
          if (c instanceof MessagesController) {
            ((MessagesController) c).switchInline(message.viaBotUserId != 0 ? message.viaBotUserId : Td.getSenderUserId(message), switchInline);
          }
        };
        if (delegate != null) {
          delegate.setActionBlocked(true);
          UI.post(act, ACTION_ANIMATION_DURATION / 2);
        } else {
          act.run();
        }
        break;
      }
      case TdApi.InlineKeyboardButtonTypeUrl.CONSTRUCTOR: {
        final String url = ((TdApi.InlineKeyboardButtonTypeUrl) type).url;
        Runnable act = () -> {
          if (delegate != null) {
            delegate.setActionBlocked(false);
          }
          openActionUrl(controller, tdlib, view, delegate, currentContextId, url, needVerify);
        };
        if (delegate != null) {
          delegate.setActionBlocked(true);
          UI.post(act, ACTION_ANIMATION_DURATION / 2);
        } else {
          act.run();
        }
        break;
      }
      case TdApi.InlineKeyboardButtonTypeLoginUrl.CONSTRUCTOR: {
        if (message == null) {
          break;
        }
        if (delegate != null) {
          delegate.makeActive();
          delegate.showProgressDelayed();
        }
        TdApi.InlineKeyboardButtonTypeLoginUrl button = (TdApi.InlineKeyboardButtonTypeLoginUrl) type;
        tdlib.send(
          new TdApi.GetLoginUrlInfo(message.chatId, message.id, button.id),
          getLoginCallbackStatic(controller, tdlib, view, message, delegate, currentContextId, button, needVerify)
        );
        break;
      }
      case TdApi.InlineKeyboardButtonTypeDisabled.CONSTRUCTOR: {
        break;
      }
      default: {
        Td.assertInlineKeyboardButtonType_3a46e70a();
        throw Td.unsupported(type);
      }
    }
  }

  private static Tdlib.ResultHandler<TdApi.LoginUrlInfo> getLoginCallbackStatic (ViewController<?> controller, Tdlib tdlib, View view, TdApi.Message message, @Nullable InlineButtonActionDelegate delegate, int currentContextId, TdApi.InlineKeyboardButtonTypeLoginUrl button, boolean needVerify) {
    return (loginUrlInfo, error) -> UI.post(() -> {
      if (delegate != null && currentContextId == delegate.getContextId()) {
        delegate.makeInactive();
      }

      if (controller.isDestroyed() || (delegate != null && delegate.isDestroyed())) {
        return;
      }

      ViewController<?> c = controller.context().navigation().getCurrentStackItem();
      if (!(c instanceof MessagesController) || c.getChatId() != message.chatId) {
        return;
      }

      if (error != null) {
        UI.showError(error);
        openActionUrl(controller, tdlib, view, delegate, currentContextId, button.url, needVerify);
        return;
      }

      switch (loginUrlInfo.getConstructor()) {
        case TdApi.LoginUrlInfoOpen.CONSTRUCTOR: {
          TdApi.LoginUrlInfoOpen open = (TdApi.LoginUrlInfoOpen) loginUrlInfo;
          tdlib.ui()
            .openUrl(controller, open.url, createOpenParameters(controller, view, delegate, currentContextId)
            .disableInstantView()
            .requireOpenPrompt(!open.skipConfirmation));
          break;
        }
        case TdApi.LoginUrlInfoRequestConfirmation.CONSTRUCTOR:
          TdApi.LoginUrlInfoRequestConfirmation confirm = (TdApi.LoginUrlInfoRequestConfirmation) loginUrlInfo;
          List<ListItem> items = new ArrayList<>();
          items.add(new ListItem(ListItem.TYPE_CHECKBOX_OPTION_MULTILINE,
            R.id.btn_signIn, 0,
            Lang.getString(R.string.LogInAsOn,
              (target, argStart, argEnd, argIndex, needFakeBold) -> argIndex == 1 ?
                new CustomTypefaceSpan(null, ColorId.textLink) :
                Lang.newBoldSpan(needFakeBold),
              tdlib.accountName(),
              confirm.domain),
            true
          ));
          if (confirm.requestWriteAccess) {
            items.add(new ListItem(ListItem.TYPE_CHECKBOX_OPTION_MULTILINE,
              R.id.btn_allowWriteAccess,
              0,
              Lang.getString(R.string.AllowWriteAccess, Lang.boldCreator(), tdlib.cache().userName(confirm.botUserId)),
              true
            ));
          }
          controller.showSettings(
            new SettingsWrapBuilder(R.id.btn_open)
            .addHeaderItem(Lang.getString(R.string.OpenLinkConfirm, (target, argStart, argEnd, spanIndex, needFakeBold) -> new CustomTypefaceSpan(null, ColorId.textLink), confirm.url))
            .setRawItems(items)
            .setIntDelegate((id, result) -> {
              boolean needSignIn = items.get(0).isSelected();
              boolean needWriteAccess = items.size() > 1 && items.get(1).isSelected();
              if (needSignIn) {
                if (delegate != null) {
                  delegate.makeActive();
                  delegate.showProgressDelayed();
                }
                tdlib.send(
                  new TdApi.GetLoginUrl(message.chatId, message.id, button.id, needWriteAccess),
                  getLoginUrlCallbackStatic(controller, tdlib, view, message, delegate, currentContextId, button, needVerify)
                );
              } else {
                openActionUrl(controller, tdlib, view, delegate, currentContextId, button.url, false);
              }
            })
            .setSettingProcessor((item, itemView, isUpdate) -> {
              switch (item.getViewType()) {
                case ListItem.TYPE_CHECKBOX_OPTION:
                case ListItem.TYPE_CHECKBOX_OPTION_MULTILINE:
                case ListItem.TYPE_CHECKBOX_OPTION_WITH_AVATAR:
                  ((CheckBoxView) itemView.getChildAt(0)).setChecked(item.isSelected(), isUpdate);
                  break;
              }
            })
            .setOnSettingItemClick(confirm.requestWriteAccess ? (itemView, settingsId, item, doneButton, settingsAdapter, window) -> {
              final int itemId = item.getId();
              if (itemId == R.id.btn_signIn) {
                boolean needSignIn = settingsAdapter.getCheckIntResults().get(R.id.btn_signIn) == R.id.btn_signIn;
                if (!needSignIn) {
                  items.get(1).setSelected(false);
                  settingsAdapter.updateValuedSettingById(R.id.btn_allowWriteAccess);
                }
              } else if (itemId == R.id.btn_allowWriteAccess) {
                boolean needWriteAccess = settingsAdapter.getCheckIntResults().get(R.id.btn_allowWriteAccess) == R.id.btn_allowWriteAccess;
                if (needWriteAccess) {
                  items.get(0).setSelected(true);
                  settingsAdapter.updateValuedSettingById(R.id.btn_signIn);
                }
              }
            } : null)
            .setSaveStr(R.string.Open)
            .setRawItems(items)
          );
          break;
        default: {
          Td.assertLoginUrlInfo_7af29c11();
          throw Td.unsupported(loginUrlInfo);
        }
      }
    });
  }

  private static Tdlib.ResultHandler<TdApi.HttpUrl> getLoginUrlCallbackStatic (ViewController<?> controller, Tdlib tdlib, View view, TdApi.Message message, @Nullable InlineButtonActionDelegate delegate, int currentContextId, TdApi.InlineKeyboardButtonTypeLoginUrl button, boolean needVerify) {
    return (httpUrl, error) -> UI.post(() -> {
      if (delegate != null && currentContextId == delegate.getContextId()) {
        delegate.makeInactive();
      }

      if (controller.isDestroyed() || (delegate != null && delegate.isDestroyed())) {
        return;
      }

      ViewController<?> c = controller.context().navigation().getCurrentStackItem();
      if (!(c instanceof MessagesController) || c.getChatId() != message.chatId) {
        return;
      }

      if (error != null) {
        UI.showError(error);
        openActionUrl(controller, tdlib, view, delegate, currentContextId, button.url, needVerify);
      } else {
        tdlib.ui().openUrl(controller, httpUrl.url, createOpenParameters(controller, view, delegate, currentContextId).disableInstantView());
      }
    });
  }

  private static Tdlib.ResultHandler<TdApi.CallbackQueryAnswer> getAnswerCallbackStatic (ViewController<?> controller, Tdlib tdlib, View view, TdApi.Message message, @Nullable InlineButtonActionDelegate delegate, int currentContextId, boolean isGame) {
    return (answer, error) -> {
      if (error != null) {
        if (error.code == 502) {
          UI.showBotDown(tdlib.messageUsername(message));
          return;
        }
        UI.showError(error);
        tdlib.ui().post(() -> {
          if (delegate != null && currentContextId == delegate.getContextId()) {
            delegate.makeInactive();
          }
        });
      } else {
        final CharSequence answerText;
        if (answer.text.isEmpty()) {
          answerText = null;
        } else {
          answerText = Emoji.instance().replaceEmoji(answer.text);
        }

        final boolean showAlert = answer.showAlert;
        final String url = answer.url;

        tdlib.ui().post(() -> {
          if (delegate != null && currentContextId == delegate.getContextId()) {
            delegate.makeInactive();
          }

          if (controller.isDestroyed() || (delegate != null && delegate.isDestroyed())) {
            return;
          }

          ViewController<?> c = controller.context().navigation().getCurrentStackItem();
          boolean isMessagesController = c instanceof MessagesController;

          if (c == null || c.getChatId() != message.chatId) {
            return;
          }

          if (!StringUtils.isEmpty(url)) {
            if (isGame && isMessagesController) {
              ((MessagesController) c).openGame(message.viaBotUserId != 0 ? message.viaBotUserId : Td.getSenderUserId(message), ((TdApi.MessageGame) message.content).game, url, message);
            } else {
              c.openLinkAlert(url, createOpenParameters(controller, view, delegate, currentContextId));
            }
          }
          if (answerText != null) {
            if (showAlert || !isMessagesController) {
              c.openOkAlert(tdlib.messageUsername(message), answerText);
            } else {
              ((MessagesController) c).showCallbackToast(answerText);
            }
          }
        });
      }
    };
  }

  public static class Button implements FactorAnimator.Target, DrawableProvider, TdlibEmojiManager.Watcher {
    private final @NonNull TGMessage parent;
    private final Path path;
    private final Rect dirtyRect;
    private EmojiString wrapper;
    private @Nullable TdApi.InlineKeyboardButtonType type;
    private @Nullable TdApi.ButtonStyle style;
    private long iconCustomEmojiId;
    private int iconStride;
    private @Nullable TdlibEmojiManager.Entry customEmojiEntry;
    private boolean customEmojiRequested;
    private boolean customEmojiDestroyed;
    private @Nullable ImageFile customEmojiThumbnail, customEmojiImageFile;
    private @Nullable GifFile customEmojiGifFile;
    private TGInlineKeyboard context;
    private boolean needFakeBold;

    private @DrawableRes int customIconRes;
    private boolean customIconReverse;
    private @ColorId int customColorId;
    private boolean isCustom;
    private String currencyChar;
    private float currencyCharWidth;

    private static int getIconStride (long iconCustomEmojiId) {
      return iconCustomEmojiId != 0 ? Screen.dp(26f) : 0;
    }

    private static int getWrapMaxWidth (int maxWidth, int iconStride) {
      return iconStride != 0 ? Math.max(1, maxWidth - Screen.dp(7f) - iconStride) : maxWidth;
    }

    private static boolean styleEquals (@Nullable TdApi.ButtonStyle a, @Nullable TdApi.ButtonStyle b) {
      if (a == b) {
        return true;
      }
      return a != null && b != null && a.getConstructor() == b.getConstructor();
    }

    public Button (TGInlineKeyboard context, @NonNull TGMessage parent, TdApi.InlineKeyboardButton button, int maxWidth) {
      this.context = context;
      this.parent = parent;
      this.path = new Path();
      this.dirtyRect = new Rect();
      this.style = button.style;
      this.iconCustomEmojiId = button.iconCustomEmojiId;
      this.iconStride = getIconStride(button.iconCustomEmojiId);
      String text = uppercase(cleanButtonText(button.text));
      this.needFakeBold = Text.needFakeBold(text);
      TextPaint textPaint = Paints.getBoldPaint14(needFakeBold);
      this.wrapper = new EmojiString(text, getWrapMaxWidth(maxWidth, iconStride), textPaint);
      this.type = button.type;
      if (type != null && type.getConstructor() == TdApi.InlineKeyboardButtonTypeBuy.CONSTRUCTOR) {
        currencyChar = CurrencyUtils.getCurrencyChar(((TdApi.MessageInvoice) parent.getMessage().content).currency);
        currencyCharWidth = U.measureText(currencyChar, Paints.getBoldTextPaint(CURRENCY_TEXT_SIZE_DP));
      }
      initCustomEmoji();
    }

    public float getPreferredMinWidth () {
      return wrapper.getPreferredMinWidth() + iconStride;
    }

    public Button (TGInlineKeyboard context, @NonNull TGMessage parent, String text, @DrawableRes int iconRes, int maxWidth) {
      this.context = context;
      this.parent = parent;
      this.path = new Path();
      this.dirtyRect = new Rect();
      this.needFakeBold = Text.needFakeBold(text);
      TextPaint textPaint = Paints.getBoldPaint14(needFakeBold);
      this.wrapper = new EmojiString(text, maxWidth - (iconRes != 0 ? Screen.dp(24f) / 2 + Screen.dp(CUSTOM_ICON_PADDING) : 0), textPaint);
      this.customIconRes = iconRes;
      this.isCustom = true;
    }

    private String uppercase (String text) {
      return useWhiteMode() ? text : text.toUpperCase(Locale.ROOT);
    }

    public void set (TdApi.InlineKeyboardButton button, int maxWidth) {
      final TdApi.InlineKeyboardButtonType oldType = this.type;
      final TdApi.ButtonStyle newStyle = button.style;
      final long newIconCustomEmojiId = button.iconCustomEmojiId;
      final boolean typeChanged = !Td.equalsTo(oldType, button.type);
      final boolean styleChanged = !styleEquals(this.style, newStyle);
      final boolean iconChanged = this.iconCustomEmojiId != newIconCustomEmojiId;

      this.type = button.type;
      this.style = newStyle;

      if (iconChanged) {
        clearCustomEmoji();
        this.iconCustomEmojiId = newIconCustomEmojiId;
        this.iconStride = getIconStride(newIconCustomEmojiId);
        initCustomEmoji();
      } else if (newIconCustomEmojiId != 0 && customEmojiDestroyed) {
        initCustomEmoji();
      }

      if (typeChanged) {
        if (this.type != null && this.type.getConstructor() == TdApi.InlineKeyboardButtonTypeBuy.CONSTRUCTOR) {
          currencyChar = CurrencyUtils.getCurrencyChar(((TdApi.MessageInvoice) parent.getMessage().content).currency);
          currencyCharWidth = U.measureText(currencyChar, Paints.getBoldTextPaint(CURRENCY_TEXT_SIZE_DP));
        } else {
          currencyChar = null;
          currencyCharWidth = 0f;
        }
      }

      String text = uppercase(cleanButtonText(button.text));
      final int wrapMaxWidth = getWrapMaxWidth(maxWidth, iconStride);
      final boolean textChanged = !wrapper.getText().equals(text);
      final boolean reset = textChanged || styleChanged || iconChanged;
      if (textChanged || iconChanged || wrapper.getMaxWidth() != wrapMaxWidth) {
        this.needFakeBold = Text.needFakeBold(text);
        TextPaint textPaint = Paints.getBoldPaint14(needFakeBold);
        this.wrapper = new EmojiString(text, wrapMaxWidth, textPaint);
      }
      if (reset || typeChanged) {
        if (contextId == Integer.MAX_VALUE) {
          contextId = 0;
        } else {
          contextId++;
        }
        if (currentTooltip != null) {
          currentTooltip.hideNow();
          currentTooltip = null;
        }
      }
      if (reset) {
        if (isActive()) {
          forceResetSelection();
        }
        forceHideProgress();
      }
    }

    private void initCustomEmoji () {
      customEmojiDestroyed = false;
      customEmojiRequested = false;
      customEmojiEntry = null;
      customEmojiThumbnail = null;
      customEmojiImageFile = null;
      customEmojiGifFile = null;
      if (iconCustomEmojiId != 0) {
        customEmojiEntry = parent.tdlib().emoji().findOrPostponeRequest(iconCustomEmojiId, this);
        if (customEmojiEntry != null && !customEmojiEntry.isNotFound()) {
          buildCustomEmoji(customEmojiEntry);
        }
      }
    }

    private void clearCustomEmoji () {
      customEmojiDestroyed = true;
      if (iconCustomEmojiId != 0 && customEmojiEntry == null) {
        parent.tdlib().emoji().forgetWatcher(iconCustomEmojiId, this);
      }
      customEmojiEntry = null;
      customEmojiRequested = false;
      customEmojiThumbnail = null;
      customEmojiImageFile = null;
      customEmojiGifFile = null;
    }

    private void buildCustomEmoji (@NonNull TdlibEmojiManager.Entry entry) {
      TdApi.Sticker sticker = entry.value;
      if (sticker == null) {
        return;
      }
      final int size = Screen.dp(20f);
      Tdlib tdlib = parent.tdlib();
      customEmojiThumbnail = TD.toImageFile(tdlib, sticker.thumbnail);
      if (customEmojiThumbnail != null) {
        customEmojiThumbnail.setSize(size);
        customEmojiThumbnail.setScaleType(ImageFile.FIT_CENTER);
        customEmojiThumbnail.setNoBlur();
      }
      customEmojiImageFile = null;
      customEmojiGifFile = null;
      switch (sticker.format.getConstructor()) {
        case TdApi.StickerFormatTgs.CONSTRUCTOR:
        case TdApi.StickerFormatWebm.CONSTRUCTOR: {
          customEmojiGifFile = new GifFile(tdlib, sticker);
          customEmojiGifFile.setScaleType(GifFile.FIT_CENTER);
          customEmojiGifFile.setOptimizationMode(GifFile.OptimizationMode.EMOJI);
          customEmojiGifFile.setRequestedSize(size);
          break;
        }
        case TdApi.StickerFormatWebp.CONSTRUCTOR: {
          customEmojiImageFile = new ImageFile(tdlib, sticker.sticker);
          customEmojiImageFile.setSize(size);
          customEmojiImageFile.setScaleType(ImageFile.FIT_CENTER);
          customEmojiImageFile.setNoBlur();
          break;
        }
      }
    }

    @TdlibThread
    @Override
    public void onCustomEmojiLoaded (TdlibEmojiManager emojiManager, TdlibEmojiManager.Entry entry) {
      if (customEmojiDestroyed || entry.customEmojiId != iconCustomEmojiId) {
        return;
      }
      this.customEmojiEntry = entry;
      if (!entry.isNotFound()) {
        buildCustomEmoji(entry);
      }
      parent.tdlib().ui().post(() -> {
        if (!customEmojiDestroyed && !parent.isDestroyed()) {
          parent.invalidateInlineKeyboardMedia();
        }
      });
    }

    public void requestMedia (ComplexReceiver receiver, long key) {
      if (iconCustomEmojiId == 0 || customEmojiDestroyed) {
        receiver.clearReceivers(key);
        return;
      }
      if (customEmojiEntry == null && !customEmojiRequested) {
        parent.tdlib().emoji().performPostponedRequests();
        customEmojiRequested = true;
      }
      DoubleImageReceiver preview = receiver.getPreviewReceiver(key);
      preview.requestFile(null, customEmojiThumbnail);
      if (customEmojiImageFile != null) {
        receiver.getImageReceiver(key).requestFile(customEmojiImageFile);
        receiver.getGifReceiver(key).clear();
      } else if (customEmojiGifFile != null) {
        receiver.getGifReceiver(key).requestFile(customEmojiGifFile);
        receiver.getImageReceiver(key).clear();
      } else {
        receiver.getImageReceiver(key).clear();
        receiver.getGifReceiver(key).clear();
      }
    }

    public void setCustomIconReverse (boolean customIconReverse) {
      this.customIconReverse = customIconReverse;
    }

    public void setCustomColorId (int customColorId) {
      this.customColorId = customColorId;
    }

    private int row = -1, column = -1;

    private boolean useWhiteMode () {
      return context.context.useBubbles() && !isCustom;
    }

    private static final float CUSTOM_ICON_PADDING = 2f;

    public void draw (MessageView view, Canvas c, int cx, int cy, int buttonWidth, int buttonHeight, int strokePadding, RectF rounder, int row, int column) {
      draw(view, c, cx, cy, buttonWidth, buttonHeight, strokePadding, rounder, row, column, view != null ? view.getTextMediaReceiver() : null, -1L);
    }

    public void draw (MessageView view, Canvas c, int cx, int cy, int buttonWidth, int buttonHeight, int strokePadding, RectF rounder, int row, int column, @Nullable ComplexReceiver textMediaReceiver, long mediaKey) {
      final int right = cx + buttonWidth;
      final int bottom = cy + buttonHeight;
      final int radius = Screen.dp(context.context.useBubbles() && isCustom ? Theme.getBubbleMergeRadius() : 6f);

      rounder.left = cx + strokePadding; rounder.right = right - strokePadding;
      rounder.top = cy + strokePadding; rounder.bottom = bottom - strokePadding;

      boolean isOutBubble = context.context != null && context.context.isOutgoingBubble();

      if (this.row != -1 || this.column != -1) {
        forceResetSelection();
        forceHideProgress();
        this.row = row;
        this.column = column;
      }

      if (dirtyRect.left != cx || dirtyRect.right != right || dirtyRect.top != cy || dirtyRect.bottom != bottom) {
        dirtyRect.left = cx; dirtyRect.right = right;
        dirtyRect.top = cy; dirtyRect.bottom = bottom;
        path.reset();
        path.addRoundRect(rounder, radius, radius, Path.Direction.CCW);
        if (progress != null) {
          setProgressBounds();
        }
      }

      final boolean useBubbleMode = useWhiteMode();
      final boolean isStyled = !isCustom && Theme.isStyledButton(style);
      final int styleOverlayColor = isStyled ? ColorUtils.alphaColor(0.7f, Theme.getButtonStyleColor(style)) : 0;
      int inlineOutlineColor = customColorId != ColorId.NONE ? Theme.getColor(customColorId) : Theme.inlineOutlineColor(isOutBubble);
      int fillingColor = 0;

      if (useBubbleMode) {
        c.drawRoundRect(rounder, radius, radius, Paints.fillingPaint(fillingColor = context.context.getBubbleButtonBackgroundColor()));
        if (isStyled) {
          c.drawRoundRect(rounder, radius, radius, Paints.fillingPaint(styleOverlayColor));
        }
      } else {
        if (isStyled) {
          c.drawRoundRect(rounder, radius, radius, Paints.fillingPaint(styleOverlayColor));
        }
        Paint paint = Paints.getInlineButtonOuterPaint();
        paint.setColor(inlineOutlineColor);
        c.drawRoundRect(rounder, radius, radius, paint);
      }

      //noinspection ConstantConditions
      float selectionColorFactor = ALLOW_INVERSE ? (ALLOW_ALWAYS_ACTIVE && isAlwaysActive() ? selectionFactor : activeFactor) : (ALLOW_ALWAYS_ACTIVE ? selectionFactor : 0f); // : Utils.color((int) (255f * (1f - fadeFactor)), selectionChanger.getColor(inverseFactor));
      int selectionColor = useBubbleMode ? context.context.getBubbleButtonRippleColor() : ColorUtils.fromToArgb(ColorUtils.color(0x1a, inlineOutlineColor), inlineOutlineColor, selectionColorFactor);
      if (fadeFactor != 0f) {
        selectionColor = ColorUtils.color((int) ((float) Color.alpha(selectionColor) * (1f - fadeFactor)), selectionColor);
      }

      if (selectionFactor != 0f) {
        if (selectionFactor == 1f || path == null) {
          c.drawRoundRect(rounder, radius, radius, Paints.fillingPaint(selectionColor));
        } else {
          int anchorX = Math.max(Math.min(this.anchorX, buttonWidth), 0);
          int anchorY = Math.max(Math.min(this.anchorY, buttonHeight), 0);
          float selectionRadius = (float) Math.sqrt(buttonWidth * buttonWidth + buttonHeight * buttonHeight) * .5f * selectionFactor;
          float centerX = buttonWidth / 2;
          float centerY = buttonHeight / 2;
          float diffX = centerX - anchorX;
          float diffY = centerY - anchorY;
          float selectionX = cx + anchorX + diffX * selectionFactor;
          float selectionY = cy + anchorY + diffY * selectionFactor;

          final int saveCount;
          if ((saveCount = ViewSupport.clipPath(c, path)) != Integer.MIN_VALUE) {
            c.drawCircle(selectionX, selectionY, selectionRadius, Paints.fillingPaint(selectionColor));
          } else {
            c.drawRoundRect(rounder, radius, radius, Paints.fillingPaint(selectionColor));
          }
          ViewSupport.restoreClipPath(c, saveCount);
        }
      }

      //noinspection ConstantConditions
      final float textColorFactor = ALLOW_INVERSE ? (selectionFactor * activeFactor * (1f - fadeFactor)) : ALLOW_ALWAYS_ACTIVE ? selectionFactor * (1f - fadeFactor) : 0f;
      final int textColor = isStyled ? 0xFFFFFFFF : (useBubbleMode ? context.context.getBubbleButtonTextColor() : ColorUtils.fromToArgb(customColorId != ColorId.NONE ? Theme.getColor(customColorId) :Theme.inlineTextColor(isOutBubble), Theme.inlineTextActiveColor(), textColorFactor));

      int textX = cx + getButtonPadding();
      if (customIconRes != 0) {
        Drawable drawable = view.getSparseDrawable(customIconRes, ColorId.NONE);
        int iconWidth = drawable.getMinimumWidth();
        int contentWidth = wrapper.getTextWidth();
        int totalWidth = iconWidth + contentWidth;
        int offset = Screen.dp(4f);
        int iconX;
        if (Lang.rtl() ^ customIconReverse) {
          iconX = cx + buttonWidth / 2 + totalWidth / 2 + offset - iconWidth;
          textX -= iconWidth / 4 * 3 + offset - iconWidth;
        } else {
          iconX = cx + buttonWidth / 2 - totalWidth / 2 - offset;
          textX += iconWidth / 4 * 3 - offset;
        }

        Icons.drawBitmap(
          c,
          customIconRes,
          iconX,
          cy + buttonHeight / 2 - drawable.getMinimumHeight() / 2,
          Paints.getPorterDuffPaint(textColor)
        );
      } else if (iconCustomEmojiId != 0) {
        final int emojiSize = Screen.dp(20f);
        final int emojiGap = Screen.dp(6f);
        final int titleWidth = wrapper.getMaxLineWidth();
        final int totalWidth = emojiSize + emojiGap + titleWidth;
        final float contentStartX = cx + Math.max(getButtonPadding(), (buttonWidth - totalWidth) / 2f);
        final int emojiLeft = Math.round(contentStartX);
        final int emojiTop = cy + (buttonHeight - emojiSize) / 2;
        textX = Math.round(contentStartX + emojiSize + emojiGap - (wrapper.getWidth() - titleWidth) / 2f);
        if (textMediaReceiver != null && mediaKey < 0 && customEmojiEntry != null && !customEmojiEntry.isNotFound()) {
          drawCustomEmoji(c, textMediaReceiver, mediaKey, emojiLeft, emojiTop, emojiSize, textColor);
        }
      }
      Paints.getBoldPaint14(needFakeBold, Theme.inlineTextColor(isOutBubble));
      wrapper.draw(c, textX, cy + Screen.dp(12f), textColor, true);

      if (type != null) {
        int iconColor = Theme.inlineIconColor(isOutBubble);
        switch (type.getConstructor()) {
          case TdApi.InlineKeyboardButtonTypeSwitchInline.CONSTRUCTOR:
          case TdApi.InlineKeyboardButtonTypeCallbackWithPassword.CONSTRUCTOR:
          case TdApi.InlineKeyboardButtonTypeUser.CONSTRUCTOR: {
            float paddingDp;
            int iconRes;
            switch (type.getConstructor()) {
              case TdApi.InlineKeyboardButtonTypeSwitchInline.CONSTRUCTOR:
                iconRes = R.drawable.baseline_alternate_email_12;
                paddingDp = 4f;
                break;
              case TdApi.InlineKeyboardButtonTypeCallbackWithPassword.CONSTRUCTOR:
                iconRes = R.drawable.deproko_baseline_lock_16;
                paddingDp = 1f;
                break;
              case TdApi.InlineKeyboardButtonTypeUser.CONSTRUCTOR:
                iconRes = R.drawable.baseline_person_12;
                paddingDp = 4f;
                break;
              default:
                throw new RuntimeException();
            }
            Drawable icon = getSparseDrawable(iconRes, ColorId.NONE);
            int padding = Screen.dp(paddingDp);
            final Paint paint;
            if (isStyled) {
              paint = Paints.getPorterDuffPaint(progressFactor == 0f ? 0xFFFFFFFF : ColorUtils.alphaColor(1f - progressFactor, 0xFFFFFFFF));
            } else if (useBubbleMode) {
              paint = progressFactor == 0f ?
                Paints.getInlineBubbleIconPaint(textColor) :
                Paints.getPorterDuffPaint(ColorUtils.alphaColor(1f - progressFactor, textColor));
            } else if (textColorFactor == 0f && progressFactor == 0f) {
              paint = Paints.getInlineIconPorterDuffPaint(isOutBubble);
            } else {
              final int color =
                ColorUtils.fromToArgb(iconColor, Theme.inlineTextActiveColor(), textColorFactor);
              paint = Paints.getPorterDuffPaint(ColorUtils.alphaColor(1f - progressFactor, color));
            }
            Icons.drawBitmap(
              c,
              iconRes,
              dirtyRect.right - icon.getMinimumWidth() - padding,
              dirtyRect.top + padding,
              paint
            );
            drawProgress(c, useBubbleMode, isStyled, textColorFactor);
            break;
          }
          case TdApi.InlineKeyboardButtonTypeUrl.CONSTRUCTOR: {
            Drawable icon = getSparseDrawable(R.drawable.deproko_baseline_link_arrow_20, ColorId.NONE);
            Icons.drawBitmap(
              c,
              R.drawable.deproko_baseline_link_arrow_20,
              dirtyRect.right - icon.getMinimumWidth(),
              dirtyRect.top,
              isStyled ? Paints.getPorterDuffPaint(0xFFFFFFFF) :
                useBubbleMode ? Paints.getInlineBubbleIconPaint(textColor) :
                textColorFactor == 0f ? Paints.getInlineIconPorterDuffPaint(isOutBubble) :
                Paints.getPorterDuffPaint(
                  ColorUtils.fromToArgb(iconColor, Theme.inlineTextActiveColor(), textColorFactor)
                )
            );
            break;
          }
          case TdApi.InlineKeyboardButtonTypeLoginUrl.CONSTRUCTOR: {
            Drawable icon = getSparseDrawable(R.drawable.deproko_baseline_link_arrow_20, ColorId.NONE);
            final int activeColor =
              ColorUtils.fromToArgb(iconColor, Theme.inlineTextActiveColor(), textColorFactor);
            Icons.drawBitmap(
              c,
              R.drawable.deproko_baseline_link_arrow_20,
              dirtyRect.right - icon.getMinimumWidth(),
              dirtyRect.top,
              isStyled ?
                Paints.getPorterDuffPaint(ColorUtils.alphaColor(1f - progressFactor, 0xFFFFFFFF)) :
                useBubbleMode ?
                  Paints.getInlineBubbleIconPaint(
                    ColorUtils.alphaColor(1f - progressFactor, textColor)
                  ) :
                  textColorFactor == 0f && progressFactor == 1f ?
                    Paints.getInlineIconPorterDuffPaint(isOutBubble) :
                    Paints.getPorterDuffPaint(ColorUtils.alphaColor(1f - progressFactor, activeColor))
            );
            drawProgress(c, useBubbleMode, isStyled, textColorFactor);
            break;
          }
          case TdApi.InlineKeyboardButtonTypeBuy.CONSTRUCTOR: {
            if (!StringUtils.isEmpty(currencyChar)) {
              int color = ColorUtils.alphaColor(1f - progressFactor, isStyled ? 0xFFFFFFFF : (useBubbleMode ? textColor : ColorUtils.fromToArgb(iconColor, Theme.inlineTextActiveColor(), textColorFactor)));
              c.drawText(currencyChar, dirtyRect.right - Screen.dp(6f) - currencyCharWidth, dirtyRect.top + getStrokePadding() + Screen.dp(12f), Paints.getBoldTextPaint(CURRENCY_TEXT_SIZE_DP, color));
            }
            drawProgress(c, useBubbleMode, isStyled, textColorFactor);
            break;
          }
          case TdApi.InlineKeyboardButtonTypeCallback.CONSTRUCTOR:
          case TdApi.InlineKeyboardButtonTypeCallbackGame.CONSTRUCTOR: {
            drawProgress(c, useBubbleMode, isStyled, textColorFactor);
            break;
          }
          case TdApi.InlineKeyboardButtonTypeCopyText.CONSTRUCTOR: {
            Drawable icon = getSparseDrawable(R.drawable.baseline_content_copy_18, ColorId.NONE);
            int padding = Screen.dp(4f);
            final Paint paint;
            if (isStyled) {
              paint = Paints.getPorterDuffPaint(0xFFFFFFFF);
            } else if (useBubbleMode) {
              paint = Paints.getInlineBubbleIconPaint(textColor);
            } else if (textColorFactor == 0f) {
              paint = Paints.getInlineIconPorterDuffPaint(isOutBubble);
            } else {
              paint = Paints.getPorterDuffPaint(ColorUtils.fromToArgb(iconColor, Theme.inlineTextActiveColor(), textColorFactor));
            }
            Icons.drawBitmap(
              c,
              R.drawable.baseline_content_copy_18,
              dirtyRect.right - icon.getMinimumWidth() - padding,
              dirtyRect.top + padding,
              paint
            );
            break;
          }
          case TdApi.InlineKeyboardButtonTypeWebApp.CONSTRUCTOR:
          case TdApi.InlineKeyboardButtonTypeDisabled.CONSTRUCTOR:
            break;
          default: {
            Td.assertInlineKeyboardButtonType_3a46e70a();
            throw Td.unsupported(type);
          }
        }
      } else {
        drawProgress(c, useBubbleMode, isStyled, textColorFactor);
        // TODO
      }
    }

    private void drawCustomEmoji (Canvas c, ComplexReceiver receiver, long mediaKey, int left, int top, int size, int tintColor) {
      final int right = left + size;
      final int bottom = top + size;
      final boolean needRepainting = customEmojiEntry != null && customEmojiEntry.value != null && TD.needThemedColorFilter(customEmojiEntry.value);
      final float scale = customEmojiEntry != null && customEmojiEntry.value != null ? TextMedia.getScale(customEmojiEntry.value, size) : 1f;
      final int restoreToCount;
      if (scale != 1f) {
        restoreToCount = Views.save(c);
        c.scale(scale, scale, left + size / 2f, top + size / 2f);
      } else {
        restoreToCount = -1;
      }
      Receiver content;
      if (customEmojiImageFile != null) {
        ImageReceiver image = receiver.getImageReceiver(mediaKey);
        image.setBounds(left, top, right, bottom);
        content = image;
      } else if (customEmojiGifFile != null) {
        GifReceiver gif = receiver.getGifReceiver(mediaKey);
        gif.setBounds(left, top, right, bottom);
        content = gif;
      } else {
        content = null;
      }
      DoubleImageReceiver preview = content == null || content.needPlaceholder() ? receiver.getPreviewReceiver(mediaKey) : null;
      if (preview != null) {
        if (needRepainting) {
          preview.setPorterDuffColorFilter(tintColor);
        } else {
          preview.disablePorterDuffColorFilter();
        }
        preview.setBounds(left, top, right, bottom);
        preview.draw(c);
      }
      if (content != null) {
        if (needRepainting) {
          content.setPorterDuffColorFilter(tintColor);
        } else {
          content.disablePorterDuffColorFilter();
        }
        content.draw(c);
      }
      if (scale != 1f) {
        Views.restore(c, restoreToCount);
      }
    }

    private void drawProgress (Canvas c, boolean useBubbleMode, boolean isStyled, float textColorFactor) {
      if (progress != null) {
        final int color = isStyled ? 0xFFFFFFFF : (useBubbleMode ? context.context.getBubbleButtonTextColor() : ColorUtils.fromToArgb(customColorId != ColorId.NONE ? Theme.getColor(customColorId) :Theme.inlineIconColor(context.context != null && context.context.isOutgoingBubble()), Theme.inlineTextActiveColor(), textColorFactor));
        final int progressColor = ColorUtils.color((int) ((float) Color.alpha(color) * progressFactor), color);
        progress.forceColor(progressColor);
        progress.draw(c);
      }
    }

    // View

    private @Nullable
    ViewProvider viewProvider;

    public void setViewProvider (@Nullable ViewProvider viewProvider) {
      this.viewProvider = viewProvider;
      final boolean isBlocked = viewProvider == null;
      if (fadeAnimator != null) {
        fadeAnimator.setIsBlocked(isBlocked);
      }
      if (activeAnimator != null) {
        activeAnimator.setIsBlocked(isBlocked);
      }
      if (selectionAnimator != null) {
        selectionAnimator.setIsBlocked(isBlocked);
      }
      if (progressAnimator != null) {
        progressAnimator.setIsBlocked(isBlocked);
      }
      if (progress != null) {
        progress.setViewProvider(viewProvider);
      }
    }

    private void invalidate () {
      if (viewProvider != null) {
        viewProvider.invalidate(dirtyRect);
      }
    }

    // Touch events

    private static final int FLAG_ACTIVE = 0x01;
    private static final int FLAG_CAUGHT = 0x02;
    private static final int FLAG_BLOCKED = 0x04;

    private int flags;
    private int anchorX, anchorY;
    private int contextId;

    private boolean isActive () {
      return (flags & FLAG_ACTIVE) != 0;
    }

    private boolean isCaught () {
      return (flags & FLAG_CAUGHT) != 0;
    }

    private boolean isBlocked () {
      return (flags & FLAG_BLOCKED) != 0;
    }

    public boolean onTouchEvent (View view, MotionEvent e, int x, int y) {
      switch (e.getAction()) {
        case MotionEvent.ACTION_DOWN: {
          flags |= FLAG_CAUGHT;
          anchorX = x; anchorY = y;
          if (!isActive() && !isBlocked()) {
            animateSelectionFactor(1f);
          }
          return true;
        }
        case MotionEvent.ACTION_MOVE: {
          anchorX = x; anchorY = y;
          return true;
        }
        case MotionEvent.ACTION_CANCEL: {
          if (isCaught()) {
            flags &= ~FLAG_CAUGHT;
            if (!isActive() && !isBlocked()) {
              cancelSelection();
            }
          }
          return true;
        }
        case MotionEvent.ACTION_UP: {
          anchorX = x; anchorY = y;
          if (isCaught()) {
            flags &= ~FLAG_CAUGHT;
            ViewUtils.onClick(view);
            performClick(view);
            return true;
          }
          return false;
        }
      }

      return true;
    }

    public void performClick (View view) {
      if (!isBlocked()) {
        performAction(view, true);
        if (!ALLOW_INVERSE || !isActive()) {
          cancelSelection();
        }
      }
    }

    private void cancelSelection () {
      animateFadeFactor(1f);
    }

    private void forceResetSelection () {
      if (fadeAnimator != null) {
        fadeAnimator.forceFactor(this.fadeFactor = 0f);
        flags &= ~FLAG_BLOCKED;
      }
      if (selectionAnimator != null) {
        selectionAnimator.forceFactor(this.selectionFactor = 0f);
      }
      if (activeAnimator != null) {
        activeAnimator.forceFactor(this.activeFactor = 0f);
        flags &= ~FLAG_ACTIVE;
      }
    }

    private TooltipOverlayView.TooltipInfo currentTooltip;

    private TooltipOverlayView.TooltipBuilder tooltip (View view) {
      return parent.context().tooltipManager().builder(view, parent.currentViews).onBuild(tooltip -> currentTooltip = tooltip).locate((targetView, outRect) -> outRect.set(dirtyRect));
    }

    public boolean performLongPress (View view) {
      if ((flags & FLAG_CAUGHT) != 0) {
        flags &= ~FLAG_CAUGHT;
        if (!isActive()) {
          cancelSelection();
          if (parent.isSponsoredMessage()) {
            return false;
          } else if (type != null) {
            switch (type.getConstructor()) {
              case TdApi.InlineKeyboardButtonTypeUrl.CONSTRUCTOR: {
                ViewController<?> c = parent.context().navigation().getCurrentStackItem();
                if (c != null) {
                  c.showCopyUrlOptions(((TdApi.InlineKeyboardButtonTypeUrl) type).url, openParameters(contextId, view), null);
                  return true;
                }
                break;
              }
              case TdApi.InlineKeyboardButtonTypeLoginUrl.CONSTRUCTOR:
                ViewController<?> c = parent.context().navigation().getCurrentStackItem();
                if (c != null) {
                  c.showCopyUrlOptions(((TdApi.InlineKeyboardButtonTypeLoginUrl) type).url, openParameters(contextId, view), () -> {
                    performAction(view, false);
                    return true;
                  });
                  return true;
                }
                break;
              case TdApi.InlineKeyboardButtonTypeCopyText.CONSTRUCTOR: {
                String copyText = ((TdApi.InlineKeyboardButtonTypeCopyText) type).text;
                if (copyText != null) {
                  UI.copyText(copyText, R.string.CopiedText);
                  return true;
                }
                break;
              }
              case TdApi.InlineKeyboardButtonTypeBuy.CONSTRUCTOR:
              case TdApi.InlineKeyboardButtonTypeCallback.CONSTRUCTOR:
              case TdApi.InlineKeyboardButtonTypeCallbackGame.CONSTRUCTOR:
              case TdApi.InlineKeyboardButtonTypeCallbackWithPassword.CONSTRUCTOR:
              case TdApi.InlineKeyboardButtonTypeDisabled.CONSTRUCTOR:
              case TdApi.InlineKeyboardButtonTypeSwitchInline.CONSTRUCTOR:
              case TdApi.InlineKeyboardButtonTypeUser.CONSTRUCTOR:
              case TdApi.InlineKeyboardButtonTypeWebApp.CONSTRUCTOR:
                break;
              default: {
                Td.assertInlineKeyboardButtonType_3a46e70a();
                throw Td.unsupported(type);
              }
            }
          } else if (isCustom && clickListener != null) {
            return clickListener.onLongClick(view, context, this);
          }
        }
      }
      return false;
    }

    // Animations

    private static final long ANIMATION_DURATION = 180l;

    private static final int SELECTION_ANIMATOR = 0;
    private static final int ACTIVE_ANIMATOR = 1;
    private static final int FADE_ANIMATOR = 2;
    private static final int PROGRESS_ANIMATOR = 3;

    private float activeFactor;
    private FactorAnimator activeAnimator;

    private void animateActiveFactor (float toFactor) {
      if (toFactor == 0f) {
        flags &= ~FLAG_ACTIVE;
      } else if (toFactor == 1f) {
        flags |= FLAG_ACTIVE;
      }
      if (activeAnimator == null) {
        activeAnimator = new FactorAnimator(ACTIVE_ANIMATOR, this, AnimatorUtils.DECELERATE_INTERPOLATOR, ANIMATION_DURATION);
        activeAnimator.setIsBlocked(viewProvider == null || !viewProvider.hasAnyTargetToInvalidate());
      }
      activeAnimator.animateTo(toFactor);
    }

    private float selectionFactor;
    private FactorAnimator selectionAnimator;

    private void animateSelectionFactor (float toFactor) {
      if (selectionAnimator == null) {
        selectionAnimator = new FactorAnimator(SELECTION_ANIMATOR, this, AnimatorUtils.DECELERATE_INTERPOLATOR, ANIMATION_DURATION);
        selectionAnimator.setIsBlocked(viewProvider == null || !viewProvider.hasAnyTargetToInvalidate());
      }
      selectionAnimator.animateTo(toFactor);
    }

    private float fadeFactor;
    private FactorAnimator fadeAnimator;

    private void animateFadeFactor (float toFactor) {
      if (toFactor == 1f) {
        flags &= ~FLAG_ACTIVE;
      }
      if (fadeAnimator == null) {
        fadeAnimator = new FactorAnimator(FADE_ANIMATOR, this, AnimatorUtils.DECELERATE_INTERPOLATOR, ANIMATION_DURATION);
        fadeAnimator.setIsBlocked(viewProvider == null || !viewProvider.hasAnyTargetToInvalidate());
      }
      flags |= FLAG_BLOCKED;
      fadeAnimator.animateTo(toFactor);
    }

    private float progressFactor;
    private @Nullable ProgressComponent progress;
    private FactorAnimator progressAnimator;

    private void setProgressBounds () {
      if (progress != null) {
        progress.setBounds(dirtyRect.right - Screen.dp(16f), dirtyRect.top, dirtyRect.right, dirtyRect.top + Screen.dp(16f));
      }
    }

    private void animateProgressFactor (float toFactor) {
      if (progress == null) {
        progress = new ProgressComponent(context.context.context(), Screen.dp(3.5f));
        progress.setViewProvider(viewProvider);
        setProgressBounds();
      }
      if (progressAnimator == null) {
        progressAnimator = new FactorAnimator(PROGRESS_ANIMATOR, this, AnimatorUtils.DECELERATE_INTERPOLATOR, ANIMATION_DURATION);
        progressAnimator.setIsBlocked(viewProvider == null || !viewProvider.hasAnyTargetToInvalidate());
      }
      progressAnimator.animateTo(toFactor);
    }

    private CancellableRunnable progressDelayed;

    public void showProgressDelayed () {
      cancelDelayedProgress();
      if (viewProvider != null && viewProvider.hasAnyTargetToInvalidate()) {
        progressDelayed = new CancellableRunnable() {
          @Override
          public void act () {
            animateProgressFactor(1f);
          }
        };
        UI.getProgressHandler().postDelayed(progressDelayed, 250l);
      } else {
        animateProgressFactor(1f);
      }
    }

    private void cancelDelayedProgress () {
      if (progressDelayed != null) {
        progressDelayed.cancel();
        progressDelayed = null;
      }
    }

    public void hideProgress () {
      cancelDelayedProgress();
      animateProgressFactor(0f);
    }

    private void forceHideProgress () {
      cancelDelayedProgress();
      if (progressAnimator != null) {
        progressAnimator.forceFactor(this.progressFactor = 0f);
      }
    }

    // Animation

    @Override
    public void onFactorChanged (int id, float factor, float fraction, FactorAnimator callee) {
      switch (id) {
        case SELECTION_ANIMATOR: {
          this.selectionFactor = factor;
          break;
        }
        case ACTIVE_ANIMATOR: {
          this.activeFactor = factor;
          break;
        }
        case FADE_ANIMATOR: {
          this.fadeFactor = factor;
          break;
        }
        case PROGRESS_ANIMATOR: {
          this.progressFactor = factor;
          break;
        }
      }
      invalidate();
    }

    @Override
    public void onFactorChangeFinished (int id, float finalFactor, FactorAnimator callee) {
      if (id == FADE_ANIMATOR) {
        if (finalFactor == 1f) {
          forceResetSelection();
        }
      }
    }

    // Handlers

    private static final boolean ALLOW_ALWAYS_ACTIVE = true;
    private static final boolean ALLOW_INVERSE = false;

    private boolean isAlwaysActive () {
      return type != null && (type.getConstructor() == TdApi.InlineKeyboardButtonTypeSwitchInline.CONSTRUCTOR || type.getConstructor() == TdApi.InlineKeyboardButtonTypeUrl.CONSTRUCTOR || type.getConstructor() == TdApi.InlineKeyboardButtonTypeLoginUrl.CONSTRUCTOR);
    }

    public void makeActive () {
      if (ALLOW_INVERSE) {
        animateActiveFactor(1f);
      } else {
        flags |= FLAG_ACTIVE;
      }
    }

    public void makeInactive () {
      cancelSelection();
      hideProgress();
    }

    public int getContextId () {
      return contextId;
    }

    private ClickListener clickListener;

    public void setClickListener (ClickListener clickListener) {
      this.clickListener = clickListener;
    }

    public TdlibUi.UrlOpenParameters openParameters (View view) {
      return openParameters(this.contextId, view);
    }

    private TdlibUi.UrlOpenParameters openParameters (int contextId, View view) {
      return parent.openParameters().tooltip(this.contextId == contextId ? tooltip(view) : null);
    }

    public void showTooltip (View view, int stringRes) {
      showTooltip(view, Lang.getString(stringRes));
    }

    public TooltipOverlayView.TooltipBuilder tooltipBuilder (View view) {
      return parent.context().tooltipManager().builder(view, viewProvider).controller(parent.controller()).locate((targetView, rect) -> rect.set(dirtyRect));
    }

    public void showTooltip (View view, CharSequence text) {
      tooltipBuilder(view).show(parent.tdlib(), text).hideDelayed();
    }

    private final InlineButtonActionDelegate actionDelegate = new InlineButtonActionDelegate() {
      @Override
      public void makeActive () {
        Button.this.makeActive();
      }

      @Override
      public void makeInactive () {
        Button.this.makeInactive();
      }

      @Override
      public void showProgressDelayed () {
        Button.this.showProgressDelayed();
      }

      @Override
      public void showProgressImmediately () {
        Button.this.cancelDelayedProgress();
        Button.this.animateProgressFactor(1f);
      }

      @Override
      public int getContextId () {
        return Button.this.getContextId();
      }

      @Override
      public void setActionBlocked (boolean blocked) {
        if (blocked) {
          flags |= FLAG_BLOCKED;
        } else {
          flags &= ~FLAG_BLOCKED;
        }
      }

      @Override
      public void getTargetBounds (@NonNull Rect outRect) {
        outRect.set(dirtyRect);
      }

      @Override
      public void onTooltipBuild (@NonNull TooltipOverlayView.TooltipInfo tooltip) {
        currentTooltip = tooltip;
      }

      @Override
      public @Nullable ViewProvider getViewProvider () {
        return parent.currentViews;
      }

      @Override
      public @NonNull TdlibUi.UrlOpenParameters createOpenParameters () {
        return parent.openParameters();
      }

      @Override
      public boolean isDestroyed () {
        return parent.isDestroyed();
      }
    };

    private void performAction (View view, boolean needVerify) {
      if (isActive()) {
        return;
      }

      if (isCustom) {
        if (clickListener != null) {
          clickListener.onClick(view, context, this);
        }
        return;
      }

      if (type == null) {
        return;
      }

      if (parent.isScheduled() && type.getConstructor() != TdApi.InlineKeyboardButtonTypeUrl.CONSTRUCTOR) {
        showTooltip(view, R.string.ErrorScheduled);
        return;
      }

      if (parent.isSponsoredMessage()) {
        makeActive();
        showProgressDelayed();
        parent.openSponsoredMessage(() ->
          parent.executeOnUiThreadOptional(this::makeInactive)
        );
        return;
      }

      TdApi.Message targetMessage = parent.findReplyMarkupMessage();
      if (targetMessage == null) {
        targetMessage = parent.getMessage();
      }
      performInlineButtonAction(context.context.controller(), context.context.tdlib(), view, targetMessage, type, needVerify, actionDelegate);
    }

    // Sparse drawable function
    private SparseArrayCompat<Drawable> sparseDrawables;
    @Override
    public final SparseArrayCompat<Drawable> getSparseDrawableHolder () { return (sparseDrawables != null ? sparseDrawables : (sparseDrawables = new SparseArrayCompat<>())); }
    @Override
    public final Resources getSparseDrawableResources () { return UI.getResources(); }
  }
}

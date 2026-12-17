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

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.OvershootInterpolator;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.loader.ComplexReceiver;
import org.thunderdog.challegram.loader.Receiver;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.TdlibUi;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Drawables;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.util.DrawableProvider;
import org.thunderdog.challegram.util.text.FormattedText;
import org.thunderdog.challegram.util.text.Text;
import org.thunderdog.challegram.util.text.TextColorSet;
import org.thunderdog.challegram.util.text.TextWrapper;

import me.vkryl.android.util.ClickHelper;
import me.vkryl.core.ColorUtils;
import me.vkryl.core.MathUtils;

public class PageBlockButtonRow extends PageBlock {
  public enum Align {
    FILL, LEFT, CENTER, RIGHT
  }

  public static final int GAP_DP = 7;

  private final RichButton[] buttons;
  private final Align align;
  private int layoutWidth = -1;

  private RichButton pressedButton;
  private RichButton touchButton;

  public PageBlockButtonRow (ViewController<?> context, @Nullable TGMessage parentMessage, @NonNull TdApi.PageBlockButtonRow row, int quoteLevel, @Nullable TdlibUi.UrlOpenParameters openParameters) {
    this(context, parentMessage, row, row.buttons, resolveAlign(row), quoteLevel, openParameters);
  }

  public PageBlockButtonRow (ViewController<?> context, @Nullable TGMessage parentMessage, @Nullable TdApi.PageBlock block, @Nullable TdApi.InlineButton[] rawButtons, @NonNull Align align, int quoteLevel, @Nullable TdlibUi.UrlOpenParameters openParameters) {
    super(context, block, quoteLevel);
    setParentMessage(parentMessage);
    this.align = align;
    final int count = rawButtons != null ? rawButtons.length : 0;
    this.buttons = new RichButton[count];
    for (int i = 0; i < count; i++) {
      this.buttons[i] = new RichButton(this, rawButtons[i], openParameters);
    }
  }

  private static Align resolveAlign (@NonNull TdApi.PageBlockButtonRow row) {
    if (row.align != null) {
      switch (row.align.getConstructor()) {
        case TdApi.PageBlockHorizontalAlignmentLeft.CONSTRUCTOR:
          return Align.LEFT;
        case TdApi.PageBlockHorizontalAlignmentCenter.CONSTRUCTOR:
          return Align.CENTER;
        case TdApi.PageBlockHorizontalAlignmentRight.CONSTRUCTOR:
          return Align.RIGHT;
      }
    }
    return Align.FILL;
  }

  @Override
  public void setRichMessage (boolean isRichMessage, boolean isOutgoingBubble) {
    super.setRichMessage(isRichMessage, isOutgoingBubble);
    for (RichButton button : buttons) {
      button.setOutgoingBubble(isOutgoingBubble);
    }
  }

  @Override
  public int getRelatedViewType () {
    return ListItem.TYPE_PAGE_BLOCK;
  }

  @Override
  public void requestIcons (ComplexReceiver receiver) {
    if (buttons.length == 0) {
      receiver.clear();
      return;
    }
    int offset = 0;
    for (RichButton button : buttons) {
      button.text.requestMedia(receiver, offset, 16);
      offset += 16;
    }
    receiver.clearReceiversWithHigherKey(offset);
  }

  @Override
  protected int computeHeight (View view, int width) {
    final int innerWidth = Math.max(0, width - getHorizontalInset() * 2);
    for (RichButton button : buttons) {
      button.prepare(innerWidth);
    }
    layout(innerWidth);
    final int buttonHeight = buttons.length == 0 ? RichButton.getButtonHeight() : buttons[0].getHeight();
    return getContentTop() + buttonHeight + Screen.dp(6f);
  }

  private int getHorizontalInset () {
    return quoteLevel * Screen.dp(12f);
  }

  private void layout (int width) {
    layoutWidth = width;
    final int count = buttons.length;
    if (count == 0) {
      return;
    }
    final int gap = Screen.dp(GAP_DP);
    final int gaps = gap * (count - 1);
    final int available = Math.max(0, width - gaps);

    int preferred = 0;
    for (RichButton button : buttons) {
      button.width = button.getPreferredWidth();
      preferred += button.width;
    }

    if (preferred > available) {
      squeeze(available, preferred);
    } else if (align == Align.FILL) {
      stretch(available);
    }

    int rowWidth = gaps;
    for (RichButton button : buttons) {
      rowWidth += button.width;
    }

    int x;
    switch (align) {
      case RIGHT:
        x = width - rowWidth;
        break;
      case CENTER:
        x = (width - rowWidth) / 2;
        break;
      case LEFT:
      case FILL:
      default:
        x = 0;
        break;
    }
    x += getHorizontalInset();
    for (RichButton button : buttons) {
      button.x = x;
      x += button.width + gap;
    }
  }

  private void stretch (int available) {
    final boolean[] fixed = new boolean[buttons.length];
    int flexible = buttons.length;
    int rest = available;
    boolean changed = true;
    while (changed && flexible > 0) {
      changed = false;
      final int share = rest / flexible;
      for (int a = 0; a < buttons.length; a++) {
        if (!fixed[a] && buttons[a].width > share) {
          fixed[a] = true;
          rest -= buttons[a].width;
          flexible--;
          changed = true;
        }
      }
    }
    if (flexible <= 0) {
      return;
    }
    final int share = rest / flexible;
    int extra = rest - share * flexible;
    for (int a = 0; a < buttons.length; a++) {
      if (!fixed[a]) {
        buttons[a].width = share + (extra-- > 0 ? 1 : 0);
      }
    }
  }

  private void squeeze (int available, int preferred) {
    int shrinkable = 0;
    for (RichButton button : buttons) {
      shrinkable += Math.max(0, button.width - button.getMinWidth());
    }
    if (shrinkable <= 0) {
      for (RichButton button : buttons) {
        button.width = button.getMinWidth();
      }
      return;
    }
    final int total = Math.min(preferred - available, shrinkable);
    int taken = 0;
    for (int a = 0; a < buttons.length; a++) {
      final RichButton button = buttons[a];
      final int room = Math.max(0, button.width - button.getMinWidth());
      int cut = a == buttons.length - 1 ? total - taken : (int) ((long) total * room / shrinkable);
      cut = Math.min(cut, room);
      button.width -= cut;
      taken += cut;
    }
  }

  @Override
  protected int getContentTop () {
    return Screen.dp(4f);
  }

  @Override
  protected int getContentHeight () {
    return buttons.length == 0 ? RichButton.getButtonHeight() : buttons[0].getHeight();
  }

  private RichButton getButtonAt (float x, float y) {
    final int top = getContentTop();
    final int buttonHeight = getContentHeight();
    if (y < top || y > top + buttonHeight) {
      return null;
    }
    for (RichButton button : buttons) {
      if (button.contains(x)) {
        return button;
      }
    }
    return null;
  }

  private void setPressedButton (@Nullable RichButton button) {
    if (pressedButton == button) {
      return;
    }
    if (pressedButton != null) {
      pressedButton.setPressed(false);
    }
    pressedButton = button;
    if (pressedButton != null) {
      pressedButton.setPressed(true);
    }
  }

  private void onButtonClick (View view, RichButton button) {
    if (button.isDisabled || button.type == null) {
      return;
    }
    TGInlineKeyboard.performInlineButtonAction(
      context,
      context.tdlib(),
      view,
      parentMessage != null ? parentMessage.getMessage() : null,
      button.type,
      false,
      null
    );
  }

  private final ClickHelper clickHelper = new ClickHelper(new ClickHelper.Delegate() {
    @Override
    public boolean needClickAt (View view, float x, float y) {
      final RichButton button = getButtonAt(x, y);
      touchButton = button != null && !button.isDisabled ? button : null;
      return touchButton != null;
    }

    @Override
    public void onClickTouchDown (View view, float x, float y) {
      setPressedButton(touchButton);
    }

    @Override
    public void onClickTouchMove (View view, float x, float y) {
      setPressedButton(getButtonAt(x, y) == touchButton ? touchButton : null);
    }

    @Override
    public void onClickTouchUp (View view, float x, float y) {
      setPressedButton(null);
      touchButton = null;
    }

    @Override
    public void onClickAt (View view, float x, float y) {
      if (touchButton != null) {
        onButtonClick(view, touchButton);
      }
    }
  });

  @Override
  protected boolean handleTouchEvent (View view, MotionEvent e) {
    return view != null && clickHelper.onTouchEvent(view, e);
  }

  @Override
  protected <T extends View & DrawableProvider> void drawInternal (T view, Canvas c, Receiver preview, Receiver receiver, @Nullable ComplexReceiver iconReceiver) {
    drawBubbleInternal(view, getDrawWidth(view), c, preview, receiver, iconReceiver);
  }

  @Override
  protected void drawBubbleInternal (@Nullable View view, int contentWidth, Canvas c, @Nullable Receiver preview, @Nullable Receiver receiver, @Nullable ComplexReceiver iconReceiver) {
    final int innerWidth = Math.max(0, contentWidth - getHorizontalInset() * 2);
    if (layoutWidth != innerWidth) {
      for (RichButton button : buttons) {
        button.prepare(innerWidth);
      }
      layout(innerWidth);
    }
    final int top = getContentTop();
    for (RichButton button : buttons) {
      final int saveCount = Views.save(c);
      c.translate(button.x, top);
      button.draw(c, iconReceiver);
      Views.restore(c, saveCount);
    }
  }

  @Override
  @Nullable
  public String getTextToCopy () {
    if (buttons.length == 0) {
      return null;
    }
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < buttons.length; i++) {
      if (i > 0) {
        sb.append(" | ");
      }
      sb.append(buttons[i].labelText);
    }
    return sb.toString();
  }

  public static class RichButton {
    private static final Paint SRC_OUT_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);

    static {
      SRC_OUT_PAINT.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_OUT));
    }

    private static final float PRESS_SCALE = 0.04f;
    private static final float PADDING_DP = 20f;
    private static final float PADDING_WITH_ICON_DP = 26f;
    private static final float MIN_PADDING_DP = 8f;
    private static final float ICON_OFFSET_X_DP = 12.33f;
    private static final float ICON_OFFSET_Y_DP = 11.66f;
    private static final float BUTTON_HEIGHT_DP = 34f;

    public final TdApi.InlineButton button;
    public final TdApi.InlineKeyboardButtonType type;
    public final TdApi.ButtonStyle style;
    public final boolean isDisabled;
    public final String labelText;

    public int x;
    public int width;

    private final PageBlockButtonRow parent;
    private final TextWrapper text;
    private final @DrawableRes int iconRes;
    private final Drawable iconDrawable;
    private boolean isOutgoingBubble;
    private int maxWidth = 1;

    private boolean pressed;
    private float pressT;
    private ValueAnimator pressAnimator;

    public RichButton (PageBlockButtonRow parent, TdApi.InlineButton button, @Nullable TdlibUi.UrlOpenParameters openParameters) {
      this.parent = parent;
      this.button = button;
      this.type = button.type;
      this.style = button.style;
      this.isDisabled = type instanceof TdApi.InlineKeyboardButtonTypeDisabled;

      FormattedText formatted = FormattedText.parseRichText(parent.context, button.text, openParameters);
      this.labelText = formatted != null ? formatted.text : "";

      TextColorSet dynamicColorSet = new TextColorSet() {
        @Override
        public int defaultTextColor () {
          return resolveTextColor();
        }

        @Override
        public int clickableTextColor (boolean isPressed) {
          return resolveTextColor();
        }
      };

      this.text = new TextWrapper(this.labelText, PageBlockRichText.getParagraphProvider(), dynamicColorSet)
        .addTextFlags(Text.FLAG_ALL_BOLD | Text.FLAG_NO_CLICKABLE)
        .setMaxLines(1);
      if (formatted != null && formatted.entities != null) {
        this.text.setEntities(formatted.entities, null);
      }
      this.text.setViewProvider(parent.currentViews);

      this.iconRes = getButtonIconRes(type);
      this.iconDrawable = iconRes != 0 ? Drawables.get(iconRes) : null;
    }

    public void setOutgoingBubble (boolean isOutgoingBubble) {
      this.isOutgoingBubble = isOutgoingBubble;
    }

    public void prepare (int maxWidth) {
      this.maxWidth = Math.max(1, maxWidth);
      this.text.prepare(100_000);
    }

    public static int getButtonHeight () {
      return Screen.dp(BUTTON_HEIGHT_DP);
    }

    public int getHeight () {
      return getButtonHeight();
    }

    public int getTextWidth () {
      return text.getWidth();
    }

    public int getPaddingLeft () {
      return Screen.dp(iconDrawable != null ? PADDING_WITH_ICON_DP : PADDING_DP);
    }

    public int getPaddingRight () {
      return Screen.dp(iconDrawable != null ? PADDING_WITH_ICON_DP : PADDING_DP);
    }

    public int getIconReserve () {
      return iconDrawable != null ? Screen.dp(ICON_OFFSET_X_DP) + Screen.dp(ICON_OFFSET_Y_DP) / 2 : 0;
    }

    public int getPreferredWidth () {
      return Math.min(maxWidth, getTextWidth() + getPaddingLeft() + getPaddingRight());
    }

    public int getMinWidth () {
      return Math.min(getPreferredWidth(), getHeight() + getIconReserve());
    }

    private int getTextViewportLeft () {
      return Screen.dp(MIN_PADDING_DP);
    }

    private int getTextViewportRight () {
      return width - Math.max(Screen.dp(MIN_PADDING_DP), getIconReserve());
    }

    private int getTextAvailableWidth () {
      return Math.max(1, getTextViewportRight() - getTextViewportLeft());
    }

    private float getTextX () {
      final int textWidth = getTextWidth();
      if (textWidth > getTextAvailableWidth()) {
        return getTextViewportLeft();
      }
      float tx = (width - textWidth) / 2f;
      if (iconDrawable != null) {
        tx = Math.min(tx, width - getIconReserve() - textWidth);
        tx = Math.max(tx, Screen.dp(MIN_PADDING_DP));
      }
      return tx;
    }

    @Nullable
    private TdApi.ButtonStyle getEffectiveStyle () {
      if (Theme.isDarkOutgoingBubble(isOutgoingBubble) && !(style instanceof TdApi.ButtonStylePrimary)) {
        return null;
      }
      return style;
    }

    private boolean needsSaveLayer () {
      return Theme.isDarkOutgoingBubble(isOutgoingBubble) && (style instanceof TdApi.ButtonStylePrimary);
    }

    private int resolveTextColor () {
      int color = Theme.getRichButtonTextColor(getEffectiveStyle(), isOutgoingBubble);
      return isDisabled ? ColorUtils.alphaColor(0.5f, color) : color;
    }

    private int resolveBackgroundColor (boolean isPressed) {
      if (needsSaveLayer()) {
        int color = Theme.getRichButtonTextColor(getEffectiveStyle(), isOutgoingBubble);
        return isDisabled ? ColorUtils.alphaColor(0.5f, color) : color;
      }
      TdApi.ButtonStyle eff = getEffectiveStyle();
      int color = isPressed ? Theme.getRichButtonPressedColor(eff, isOutgoingBubble) : Theme.getRichButtonBackgroundColor(eff, isOutgoingBubble);
      return isDisabled ? ColorUtils.alphaColor(0.5f, color) : color;
    }

    public boolean contains (float x) {
      return x >= this.x && x <= this.x + width;
    }

    public void setPressed (boolean pressed) {
      if (this.pressed == pressed) {
        return;
      }
      this.pressed = pressed;
      parent.currentViews.invalidate();
      if (pressed) {
        if (pressAnimator != null) {
          pressAnimator.removeAllListeners();
          pressAnimator.cancel();
          pressAnimator = null;
        }
      } else if (pressT != 0f) {
        pressAnimator = ValueAnimator.ofFloat(pressT, 0f);
        pressAnimator.addUpdateListener(animation -> {
          pressT = (float) animation.getAnimatedValue();
          parent.currentViews.invalidate();
        });
        pressAnimator.addListener(new AnimatorListenerAdapter() {
          @Override
          public void onAnimationEnd (Animator animation) {
            pressAnimator = null;
          }
        });
        pressAnimator.setInterpolator(new OvershootInterpolator(2.0f));
        pressAnimator.setDuration(350);
        pressAnimator.start();
      }
    }

    public float getPressScale () {
      if (pressed && pressT != 1f) {
        pressT = MathUtils.clamp(pressT + 0.16f);
        parent.currentViews.invalidate();
      }
      return 1f - PRESS_SCALE + PRESS_SCALE * (1f - pressT);
    }

    public void draw (Canvas c, @Nullable ComplexReceiver iconReceiver) {
      if (width <= 0) {
        return;
      }
      final int height = getHeight();
      final float radius = height / 2f;
      final float scale = getPressScale();
      final int outerSave = Views.save(c);
      if (scale != 1f) {
        c.scale(scale, scale, width / 2f, height / 2f);
      }

      final boolean saveLayer = needsSaveLayer();
      final int bgColor = resolveBackgroundColor(pressed);
      int layerSave = -1;
      if (saveLayer) {
        layerSave = c.saveLayer(0, 0, width, height, null);
      } else {
        RectF rect = Paints.getRectF();
        rect.set(0, 0, width, height);
        c.drawRoundRect(rect, radius, radius, Paints.fillingPaint(bgColor));
      }

      final int clipSave = Views.save(c);
      final int viewportLeft = getTextViewportLeft();
      final int viewportRight = getTextViewportRight();
      c.clipRect(viewportLeft, 0, viewportRight, height);
      final int textX = Math.round(getTextX());
      final int textY = Math.round((height - text.getHeight()) / 2f);
      text.draw(c, textX, viewportRight, 0, textY, null, isDisabled ? 0.5f : 1f, iconReceiver);
      Views.restore(c, clipSave);

      if (iconDrawable != null) {
        final int textColor = resolveTextColor();
        final float iconCenterX = width - Screen.dp(ICON_OFFSET_X_DP);
        final float iconCenterY = Screen.dp(ICON_OFFSET_Y_DP);
        Drawables.draw(
          c,
          iconDrawable,
          iconCenterX - iconDrawable.getMinimumWidth() / 2f,
          iconCenterY - iconDrawable.getMinimumHeight() / 2f,
          Paints.getPorterDuffPaint(textColor)
        );
      }

      if (saveLayer) {
        SRC_OUT_PAINT.setColor(bgColor);
        RectF rect = Paints.getRectF();
        rect.set(0, 0, width, height);
        c.drawRoundRect(rect, radius, radius, SRC_OUT_PAINT);
        c.restoreToCount(layerSave);
      }

      Views.restore(c, outerSave);
    }

    @DrawableRes
    private static int getButtonIconRes (@Nullable TdApi.InlineKeyboardButtonType type) {
      if (type == null) {
        return 0;
      }
      switch (type.getConstructor()) {
        case TdApi.InlineKeyboardButtonTypeCopyText.CONSTRUCTOR:
          return R.drawable.baseline_content_copy_18;
        case TdApi.InlineKeyboardButtonTypeUrl.CONSTRUCTOR:
        case TdApi.InlineKeyboardButtonTypeLoginUrl.CONSTRUCTOR:
          return R.drawable.deproko_baseline_link_arrow_20;
        case TdApi.InlineKeyboardButtonTypeSwitchInline.CONSTRUCTOR:
          return R.drawable.baseline_alternate_email_12;
        case TdApi.InlineKeyboardButtonTypeUser.CONSTRUCTOR:
          return R.drawable.baseline_person_12;
        case TdApi.InlineKeyboardButtonTypeCallbackWithPassword.CONSTRUCTOR:
          return R.drawable.deproko_baseline_lock_16;
        default:
          return 0;
      }
    }
  }
}

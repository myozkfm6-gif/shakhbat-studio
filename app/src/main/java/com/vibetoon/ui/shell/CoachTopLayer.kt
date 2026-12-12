package com.vibetoon.ui.shell

import android.graphics.PixelFormat
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.findViewTreeViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.findViewTreeSavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.vibetoon.domain.tutorial.CoachLayer

/**
 * 0.4.2: верхний слой урока. Меню (DropdownMenu), всплывающие панели и меню кистей - это отдельные окна-панели Android
 * (TYPE_APPLICATION_PANEL) над окном редактора, поэтому карточка урока, нарисованная в окне редактора, оказывалась
 * ПОД ними (меню «Направляющие» закрывало текст шага). Здесь подсветка и карточка живут в собственных окнах типа
 * [CoachLayer.WINDOW_TYPE] (TYPE_APPLICATION_ABOVE_SUB_PANEL) - этот подслой всегда выше любых панелей того же окна.
 *
 * - [touchable] = false: окно на всю область редактора, касания проходят насквозь (FLAG_NOT_TOUCHABLE) - только рисунок
 *   подсветки и стрелок;
 * - [touchable] = true: окно размером ровно с карточку (касания вне неё идут к окнам ниже - FLAG_NOT_TOUCH_MODAL).
 *
 * [x], [y] - левый верх в координатах окна редактора (px), [w] - ширина, [h] - высота или [CoachLayer.WRAP] (по
 * содержимому). Окно не забирает фокус клавиатуры. CompositionLocal (тема, язык, настройки) передаются через
 * родительский контекст композиции - как у обычного Popup.
 */
@Composable
internal fun CoachTopLayer(x: Int, y: Int, w: Int, h: Int, touchable: Boolean, content: @Composable () -> Unit) {
    val host = LocalView.current
    val parent = rememberCompositionContext()
    val current by rememberUpdatedState(content)
    val view = remember {
        ComposeView(host.context).apply {
            setViewTreeLifecycleOwner(host.findViewTreeLifecycleOwner())
            setViewTreeViewModelStoreOwner(host.findViewTreeViewModelStoreOwner())
            setViewTreeSavedStateRegistryOwner(host.findViewTreeSavedStateRegistryOwner())
            setParentCompositionContext(parent)
            setContent { current() }
        }
    }
    val wm = remember { host.context.getSystemService(WindowManager::class.java) }
    val params = remember {
        WindowManager.LayoutParams().apply {
            type = CoachLayer.WINDOW_TYPE
            format = PixelFormat.TRANSLUCENT
            gravity = Gravity.TOP or Gravity.START
            flags = CoachLayer.flags(touchable)
            title = "VibeToon coach"
        }
    }
    fun place(): Boolean {
        val loc = IntArray(2)
        host.rootView.getLocationOnScreen(loc)
        val nx = loc[0] + x; val ny = loc[1] + y
        val nw = w.coerceAtLeast(1); val nh = if (h == CoachLayer.WRAP) WindowManager.LayoutParams.WRAP_CONTENT else h.coerceAtLeast(1)
        val changed = params.x != nx || params.y != ny || params.width != nw || params.height != nh
        params.x = nx; params.y = ny; params.width = nw; params.height = nh
        params.token = host.applicationWindowToken
        return changed
    }
    DisposableEffect(host) {
        var added = false
        if (host.applicationWindowToken != null && wm != null) {
            place()
            added = runCatching { wm.addView(view, params) }.isSuccess
        }
        onDispose {
            if (added) runCatching { wm?.removeViewImmediate(view) }
            view.disposeComposition()
        }
    }
    SideEffect {
        if (view.isAttachedToWindow && place()) runCatching { wm?.updateViewLayout(view, params) }
    }
}

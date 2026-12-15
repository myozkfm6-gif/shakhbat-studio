package com.vibetoon.ui.timeline

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vibetoon.ui.MainViewModel
import com.vibetoon.ui.i18n.Text

/**
 * Спринт 44: «Кривая ключа» в свойствах слоя. Показывается, когда у выбранного слоя однозначно выбран один ключ:
 * тапнут один ромб на таймлайне или плейхед стоит на ключе слоя. Пресеты плавности и «График…» меняют только этот
 * ключ (переход до следующего ключа); остальные ключи слоя и другие слои не трогаются. Для пачки ключей - кнопка
 * «Общая кривая» на таймлайне.
 */
@Composable
fun KeyCurveSection(vm: MainViewModel, id: Int) {
    val animation by vm.animation.collectAsStateWithLifecycle()
    val keySel by vm.keySelection.collectAsStateWithLifecycle()
    val frame by vm.frame.collectAsStateWithLifecycle()
    val playing by vm.playing.collectAsStateWithLifecycle()
    // спринт 45: выделен набор ромбов - его правит «Кривая выбранных ключей», а не ключ одного слоя из набора
    val info = remember(animation, keySel, frame, id) { if (vm.selectedKeysInfo() != null) null else vm.singleKeyInfo()?.takeIf { it.id == id } } ?: return
    val muted = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("Кривая ключа: кадр ${info.frame + 1}", fontSize = 12.sp, maxLines = 1)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            for ((type, title) in EASING_TITLES) FilterChip(
                selected = !info.custom && !info.mixed && info.easing == type, enabled = !playing, onClick = { vm.setSingleKeyEasing(type) },
                label = { Text(title, fontSize = 11.sp, maxLines = 1, softWrap = false) }, modifier = Modifier.height(30.dp)
            )
            FilterChip(
                selected = info.custom && !info.mixed, enabled = !playing, onClick = vm::openSingleKeyCurve,
                label = { Text("График…", fontSize = 11.sp, maxLines = 1, softWrap = false) }, modifier = Modifier.height(30.dp)
            )
        }
        // 0.7.5: раздельные ключи свойств (как в Alight Motion): какие свойства задаёт этот ключ, свои кривые свойств
        val mask = remember(animation, keySel, frame, id) { vm.singleKeyChannels() }
        if (mask != null) {
            val split by vm.splitKeys.collectAsStateWithLifecycle()
            val own = remember(animation, keySel, frame, id) { vm.singleKeyOwnGroups() }
            Text("Свойства ключа", fontSize = 11.sp, color = muted, maxLines = 1)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                for ((group, title) in com.vibetoon.domain.anim.Channels.GROUPS) FilterChip(
                    selected = mask and group != 0, enabled = !playing, onClick = { vm.toggleKeyChannel(group) },
                    label = { androidx.compose.material3.Text(if (group in own) com.vibetoon.ui.i18n.L(title) + " · f(x)" else com.vibetoon.ui.i18n.L(title), fontSize = 11.sp, maxLines = 1, softWrap = false) }, modifier = Modifier.height(30.dp)
                )
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = split, enabled = !playing, onClick = { vm.setSplitKeys(!split) },
                    label = { Text("Раздельные ключи", fontSize = 11.sp, maxLines = 1, softWrap = false) }, modifier = Modifier.height(30.dp)
                )
                if (own.isNotEmpty()) FilterChip(
                    selected = false, enabled = !playing, onClick = vm::clearKeyChannelCurves,
                    label = { Text("Сбросить кривые свойств", fontSize = 11.sp, maxLines = 1, softWrap = false) }, modifier = Modifier.height(30.dp)
                )
            }
            Text(if (split) "Правка ставит ключ только изменённому свойству; «f(x)» - у свойства своя кривая (выберите его в окне «График…»)"
                else "Тап по свойству добавляет его в ключ или убирает; «Раздельные ключи» - правка ставит ключ только изменённому свойству",
                fontSize = 10.sp, color = muted)
        }
        Text(if (info.mixed) "У дорожек этого ключа разные кривые: выбор задаст одну всем" else "Меняется только этот ключ, до следующего; остальные ключи не трогаются",
            fontSize = 10.sp, color = muted)
    }
}

/**
 * Спринт 45: «Кривая выбранных ключей (N)» в свойствах. Выделено несколько ромбов - в том числе по одному на разных
 * слоях: пресет плавности и «График…» задают одну кривую всему набору (только этим ключам, до следующего ключа каждого).
 */
@Composable
fun SelectedKeysCurveSection(vm: MainViewModel) {
    val animation by vm.animation.collectAsStateWithLifecycle()
    val keySel by vm.keySelection.collectAsStateWithLifecycle()
    val playing by vm.playing.collectAsStateWithLifecycle()
    val info = remember(animation, keySel) { vm.selectedKeysInfo() } ?: return
    val muted = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(com.vibetoon.domain.anim.SelectedKeyCurves.title(info.keys), fontSize = 12.sp, maxLines = 1)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            for ((type, title) in EASING_TITLES) FilterChip(
                selected = !info.custom && !info.mixed && info.easing == type, enabled = !playing, onClick = { vm.setSelectedKeysEasing(type) },
                label = { Text(title, fontSize = 11.sp, maxLines = 1, softWrap = false) }, modifier = Modifier.height(30.dp)
            )
            FilterChip(
                selected = info.custom && !info.mixed, enabled = !playing, onClick = vm::openSelectedCurveEditor,
                label = { Text("График…", fontSize = 11.sp, maxLines = 1, softWrap = false) }, modifier = Modifier.height(30.dp)
            )
        }
        Text(if (info.mixed) "У выбранных ключей разные кривые: выбор задаст одну всем" else com.vibetoon.domain.anim.SelectedKeyCurves.note(info.keys, info.layers),
            fontSize = 10.sp, color = muted)
    }
}

/**
 * Спринт 46: «Кривая ключа времени» в свойствах экземпляра символа - те же пресеты и «График…», что у обычных ключей.
 * Правит выделенные ромбы символа или ключ на кадре плейхеда (переход до следующего ключа).
 */
@Composable
fun TimeKeysCurveSection(vm: MainViewModel, id: Int) {
    val keys by vm.timeKeys.collectAsStateWithLifecycle()
    val keySel by vm.keySelection.collectAsStateWithLifecycle()
    val frame by vm.frame.collectAsStateWithLifecycle()
    val playing by vm.playing.collectAsStateWithLifecycle()
    val info = remember(keys, keySel, frame, id) { if (keys.containsKey(id)) vm.timeKeysCurveInfo(id) else null } ?: return
    val muted = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(com.vibetoon.domain.anim.TimeKeyCurves.title(info.keys), fontSize = 12.sp, maxLines = 1)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            for ((type, title) in EASING_TITLES) FilterChip(
                selected = !info.custom && !info.mixed && info.easing == type, enabled = !playing, onClick = { vm.setTimeKeysEasing(id, type) },
                label = { Text(title, fontSize = 11.sp, maxLines = 1, softWrap = false) }, modifier = Modifier.height(30.dp)
            )
            FilterChip(
                selected = info.custom && !info.mixed, enabled = !playing, onClick = { vm.openTimeKeysCurveEditor(id) },
                label = { Text("График…", fontSize = 11.sp, maxLines = 1, softWrap = false) }, modifier = Modifier.height(30.dp)
            )
        }
        Text(com.vibetoon.domain.anim.TimeKeyCurves.NOTE, fontSize = 10.sp, color = muted)
    }
}

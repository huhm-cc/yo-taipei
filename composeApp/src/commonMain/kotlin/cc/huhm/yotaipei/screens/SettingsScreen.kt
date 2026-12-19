package cc.huhm.yotaipei

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlin.coroutines.cancellation.CancellationException

@Composable
fun SettingsScreen(app: AppState) {
    val s = Yo.s
    val c = Yo.colors
    val session = app.session
    var me by remember { mutableStateOf<Me?>(null) }
    var nickname by remember { mutableStateOf(session.nickname) }
    var apiBase by remember { mutableStateOf(session.apiBaseOverride) }
    var adminToken by remember { mutableStateOf(session.adminToken) }

    LaunchedEffect(Unit) {
        try {
            val m = app.api.me()
            me = m
            if (nickname.isBlank()) nickname = m.nickname
            session.updateNickname(m.nickname)
        } catch (e: CancellationException) {
            throw e
        } catch (ignored: Throwable) {
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 760.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // 個人資料
            PixelPanel(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Mascot(size = 56.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(me?.nickname ?: session.nickname.ifBlank { s.traveler }, style = Yo.type.title, color = c.text)
                            val st = me?.stats
                            if (st != null) Text(s.profileStats(st.posts, st.favorites, st.badges, st.itineraries), style = Yo.type.label, color = c.textMuted)
                        }
                    }
                    PixelTextField(nickname, { nickname = it }, label = s.nickname, maxLength = 20)
                    PixelButton(s.save, {
                        val n = nickname.trim()
                        if (n.isEmpty()) return@PixelButton
                        app.runSafe {
                            val r = app.api.updateNickname(n)
                            session.updateNickname(r.nickname)
                            me = me?.copy(nickname = r.nickname)
                            app.toast(app.s.saved)
                        }
                    }, small = true, icon = PixelIcons.Check)
                    Row {
                        PixelButton(s.myFavorites, { app.push(Route.Favorites) }, small = true, color = c.surface, contentColor = c.text, icon = PixelIcons.Heart)
                        Spacer(Modifier.width(6.dp))
                        PixelButton(s.myAds, { app.push(Route.MyAds) }, small = true, color = c.surface, contentColor = c.text, icon = PixelIcons.Megaphone)
                    }
                }
            }

            // 語言與外觀
            PixelPanel(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(s.language, icon = PixelIcons.Globe)
                    ChoiceChips(listOf(Lang.ZH, Lang.EN), session.lang, { it.label }, { session.updateLang(it) }, color = c.primary)
                    SectionHeader(s.theme, icon = if (session.dark) PixelIcons.Moon else PixelIcons.Sun)
                    ChoiceChips(listOf(false, true), session.dark, { if (it) s.nightMode else s.dayMode }, { session.updateDark(it) }, color = c.primary)
                }
            }

            // 伺服器
            PixelPanel(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(s.server, icon = PixelIcons.Gear)
                    Text(s.serverHint(defaultApiBase()), style = Yo.type.label, color = c.textMuted)
                    PixelTextField(apiBase, { apiBase = it }, placeholder = defaultApiBase(), keyboardType = KeyboardType.Uri, maxLength = 300)
                    Row {
                        PixelButton(s.save, {
                            session.updateApiBase(apiBase)
                            app.refreshBasics()
                            app.explore.load()
                            app.feed.refresh()
                            app.toast(app.s.saved)
                        }, small = true, icon = PixelIcons.Check)
                        Spacer(Modifier.width(6.dp))
                        PixelButton(s.resetDefault, {
                            apiBase = ""
                            session.updateApiBase("")
                            app.refreshBasics()
                            app.toast(app.s.saved)
                        }, small = true, color = c.surface, contentColor = c.text)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(s.adminToken, style = Yo.type.bodySmall, color = c.textMuted)
                    PixelTextField(adminToken, { adminToken = it }, placeholder = "ADMIN_TOKEN", maxLength = 200)
                    PixelButton(s.save, {
                        session.updateAdminToken(adminToken)
                        app.toast(app.s.saved)
                    }, small = true, icon = PixelIcons.Check)
                }
            }

            // 關於
            PixelPanel(Modifier.fillMaxWidth(), fill = c.surfaceAlt) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionHeader(s.about, icon = PixelIcons.Star)
                    Text("遊台北 YoTaipei v${appVersionName()} · ${platformName()}", style = Yo.type.body, color = c.text)
                    val f = app.meta?.features
                    Text(s.featureStatus(f?.ai == true, f?.cwa == true, f?.tdx == true), style = Yo.type.label, color = c.textMuted)
                    Text(s.credits, style = Yo.type.label, color = c.textMuted)
                    Text("ID: ${session.userId}", style = Yo.type.label, color = c.textMuted)
                }
            }
        }
    }
}

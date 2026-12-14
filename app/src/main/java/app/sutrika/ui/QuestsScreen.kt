package app.sutrika.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun QuestsScreen() {
    val rows = listOf(
        Triple("Phone down by bedtime", "Verified by phone", Pair(Color(0xFF16332C), Color(0xFF7FE3CC))),
        Triple("Steady walk", "Verified by phone and watch", Pair(Color(0xFF16332C), Color(0xFF7FE3CC))),
        Triple("Protein floor", "From your food log", Pair(Color(0xFF1C2340), Color(0xFFB4C5FF))),
        Triple("Food in budget", "From your food log", Pair(Color(0xFF1C2340), Color(0xFFB4C5FF))),
        Triple("Strength", "Your word", Pair(Sk.Surface2, Color(0xFFC9CDD6))),
        Triple("Sleep target", "Your entry, later the watch", Pair(Sk.Surface2, Color(0xFFC9CDD6))),
    )
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenTitle("Quests", "Coming in the game update")
        Panel {
            Text("Daily quests, XP, streaks, chests, leagues and a gem shop.", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text("Your goals are already being tracked, so the days you log now will count when it arrives.",
                fontSize = 13.sp, color = Sk.Muted)
        }
        Panel {
            PanelTitle("Planned quests", "how each is checked")
            rows.forEach { (name, how, colors) ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                    Text(name, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Text(how, fontSize = 11.sp, color = colors.second,
                        modifier = Modifier.clip(CircleShape).background(colors.first).padding(horizontal = 8.dp, vertical = 3.dp))
                }
            }
            Text("Phone down needs the Termux bridge, the next build after this.", fontSize = 12.sp, color = Sk.Muted)
        }
    }
}

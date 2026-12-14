package io.github.sevgjan.racer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.SimpleLightScreen
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightScrollView
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.LightTheme
import com.thelightphone.sdk.ui.LightThemeController
import com.thelightphone.sdk.ui.LightThemeTokens
import com.thelightphone.sdk.ui.LightTopBar
import com.thelightphone.sdk.ui.LightTopBarCenter
import com.thelightphone.sdk.ui.gridUnitsAsDp

class HelpScreen(sealedActivity: SealedLightActivity) : SimpleLightScreen<Unit>(sealedActivity) {
    @Composable
    override fun Content() {
        val themeColors by LightThemeController.colors.collectAsState()
        LightTheme(colors = themeColors) {
            Column(Modifier.fillMaxSize().background(LightThemeTokens.colors.background)) {
                LightTopBar(
                    leftButton = LightBarButton.LightIcon(LightIcons.BACK, onClick = { goBack() }),
                    center = LightTopBarCenter.Text("How to play"),
                )
                LightScrollView(modifier = Modifier.weight(1f).fillMaxWidth().padding(start = 2f.gridUnitsAsDp())) {
                    Section("Drive") {
                        Paragraph("Hold the left or right side of the screen to steer; the arrows show which side you hold. The gas is always on; hold both sides to brake. BOOST gives a burst of speed.")
                        Paragraph("In Settings you can switch to Slide: the car follows your finger wherever you slide, and you hold GAS.")
                        Paragraph("Each stage starts from a standstill after a 3-2-1 countdown.")
                        Paragraph("On the phone a half press of the camera button brakes and a full press boosts. The volume keys set the volume; in Settings you can have them steer instead, and the side wheel too.")
                        Paragraph("Tap the middle of the road to pause.")
                    }
                    Section("The race") {
                        Paragraph("Five stages: Coast road, Desert, Night city, Mountain pass and Midnight run, each about two minutes.")
                        Paragraph("The clock is the danger. Each stage starts with 60 seconds, and two checkpoints add time. Hitting traffic or leaving the road costs speed, and speed is time.")
                        Paragraph("Near the end of each stage one of the other two cars waits as your rival. It weaves to block you and speeds up when you draw close. Pass it to open the finish line, and stay ahead: if it gets back past you, the line closes until you pass it again. On the last stage there are two.")
                        Paragraph("Run out of time and you can try that stage again with the score you had when it started.")
                    }
                    Section("Points") {
                        Paragraph("Overtake 20, close call 50, rival passed 1,000, and 100 for every second left at the finish. Every five close calls win back a boost, up to two.")
                    }
                    Section("The cars") {
                        Paragraph("ARDESIA holds the road best. PASSERO is small, quick off the line and a little faster. RAZZO is the fastest of the three.")
                        Paragraph("You start with ARDESIA. Clear stage 2 to unlock PASSERO, and stage 3 to unlock RAZZO for the last two stages. Before each stage, after a clear or when you continue, you can pick any car you have.")
                    }
                    Spacer(Modifier.height(2f.gridUnitsAsDp()))
                }
            }
        }
    }

    @Composable
    private fun Section(title: String, content: @Composable () -> Unit) {
        Column(Modifier.fillMaxWidth().padding(top = 1.5f.gridUnitsAsDp())) {
            LightText(text = title, variant = LightTextVariant.Subheading)
            Spacer(Modifier.height(0.5f.gridUnitsAsDp()))
            content()
        }
    }

    @Composable
    private fun Paragraph(text: String) {
        LightText(text = text, variant = LightTextVariant.Paragraph, modifier = Modifier.padding(bottom = 0.6f.gridUnitsAsDp(), end = 2f.gridUnitsAsDp()))
    }
}

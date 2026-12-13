package com.zenroute.router.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.zenroute.router.ui.components.ExpressiveSurface
import com.zenroute.router.ui.theme.ConcentricTokens
import com.zenroute.router.ui.theme.ZenColors
import com.zenroute.router.ui.theme.ZenType
import com.zenroute.router.ui.theme.staggeredEntrance
import com.zenroute.router.ui.theme.tactilePress

@Composable
fun ProfileSetupScreen(
    initialUsername: String,
    initialEmail: String,
    onContinue: (username: String, email: String) -> Unit
) {
    var username by remember { mutableStateOf(initialUsername) }
    var email by remember { mutableStateOf(initialEmail) }
    val canProceed = username.trim().isNotEmpty() && email.trim().contains("@")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZenColors.VoidBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = ConcentricTokens.ScreenHorizontalPad, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Text(
            text = "STEP 1 OF 3 • LOCAL PROFILE",
            style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint),
            modifier = Modifier.staggeredEntrance(0)
        )

        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.staggeredEntrance(1)
        ) {
            Text(text = "Welcome to ZenRoute", style = ZenType.DisplayHero)
            Text(
                text = "Your local AI power-strip. Set a handle and email for your workspace label and encrypted key backups.",
                style = ZenType.Body
            )
        }

        ExpressiveSurface(
            modifier = Modifier
                .fillMaxWidth()
                .staggeredEntrance(2),
            cornerRadius = ConcentricTokens.OuterCardRadius,
            contentPadding = 18.dp
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(text = "WORKSPACE IDENTITY", style = ZenType.MicroLabel)

                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ZenColors.AccentMint,
                    unfocusedBorderColor = ZenColors.HairlineMid,
                    focusedTextColor = ZenColors.TextPrimary,
                    unfocusedTextColor = ZenColors.TextPrimary,
                    cursorColor = ZenColors.AccentMint,
                    focusedContainerColor = ZenColors.SurfaceLowest,
                    unfocusedContainerColor = ZenColors.SurfaceLowest
                )

                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username", style = ZenType.Body) },
                    placeholder = { Text("e.g. ayush", style = ZenType.Body) },
                    singleLine = true,
                    shape = RoundedCornerShape(ConcentricTokens.InnerCardRadius),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email", style = ZenType.Body) },
                    placeholder = { Text("you@example.com", style = ZenType.Body) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    shape = RoundedCornerShape(ConcentricTokens.InnerCardRadius),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Stays 100% private on-device. No cloud account or telemetry.",
                    style = ZenType.MicroLabel.copy(color = ZenColors.TextTertiary)
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f, fill = true))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius + 4.dp))
                .background(
                    if (canProceed) ZenColors.AccentMint else ZenColors.SurfaceCardHigh
                )
                .tactilePress(enabled = canProceed, confirmHaptic = true) {
                    onContinue(username.trim(), email.trim())
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Save & Continue",
                style = ZenType.CardTitle.copy(
                    color = if (canProceed) ZenColors.VoidBlack else ZenColors.TextTertiary
                )
            )
        }
    }
}

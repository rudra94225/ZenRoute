package com.zenroute.router.ui.onboarding

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.zenroute.router.ui.components.ExpressiveSurface
import com.zenroute.router.ui.theme.ConcentricTokens
import com.zenroute.router.ui.theme.ZenColors
import com.zenroute.router.ui.theme.ZenIcons
import com.zenroute.router.ui.theme.ZenMotion
import com.zenroute.router.ui.theme.ZenType
import com.zenroute.router.ui.theme.staggeredEntrance
import com.zenroute.router.ui.theme.tactilePress

@Composable
fun ProfileSetupScreen(
    initialUsername: String,
    initialEmail: String,
    onContinue: (username: String, email: String) -> Unit
) {
    val focusManager = LocalFocusManager.current
    var username by remember { mutableStateOf(initialUsername) }
    var email by remember { mutableStateOf(initialEmail) }

    val cleanUser = username.trim()
    val cleanEmail = email.trim()
    val isEmailEmptyOrValid = cleanEmail.isEmpty() ||
        (cleanEmail.contains("@") && cleanEmail.substringAfter("@").contains("."))
    val canProceed = cleanUser.isNotEmpty() && isEmailEmptyOrValid

    val ctaBg by animateColorAsState(
        targetValue = if (canProceed) ZenColors.AccentMint else ZenColors.SurfaceCardHigh,
        animationSpec = ZenMotion.expressiveSpring(),
        label = "profileCtaBg"
    )
    val ctaText by animateColorAsState(
        targetValue = if (canProceed) ZenColors.VoidBlack else ZenColors.TextTertiary,
        animationSpec = ZenMotion.settleSpring(),
        label = "profileCtaText"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZenColors.VoidBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Scrollable content body
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ConcentricTokens.ScreenHorizontalPad, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredEntrance(0),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(ZenColors.AccentMintContainer)
                            .border(1.dp, ZenColors.AccentMint.copy(alpha = 0.45f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = ZenIcons.Pulse,
                            contentDescription = null,
                            tint = ZenColors.AccentMint,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = "STEP 1 OF 3",
                        style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint)
                    )
                }

                Box(
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                        .background(ZenColors.SurfaceCard)
                        .border(1.dp, ZenColors.HairlineMid, RoundedCornerShape(ConcentricTokens.ChipRadius))
                        .tactilePress { onContinue(cleanUser, if (isEmailEmptyOrValid) cleanEmail else "") }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Skip",
                        style = ZenType.MicroLabel.copy(color = ZenColors.TextSecondary)
                    )
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.staggeredEntrance(1)
            ) {
                Text(text = "Welcome to ZenRoute", style = ZenType.DisplayHero)
                Text(
                    text = "Turn your phone into a zero-bloat local AI gateway. Choose a local handle to personalize your workspace.",
                    style = ZenType.Body
                )
            }

            ExpressiveSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredEntrance(2),
                cornerRadius = ConcentricTokens.HeroCardRadius,
                contentPadding = 20.dp,
                accentGlow = if (canProceed) ZenColors.AccentMint else null
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(text = "LOCAL WORKSPACE", style = ZenType.MicroLabel)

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
                        label = { Text("Display Name", style = ZenType.Body) },
                        placeholder = { Text("e.g. Ayush", style = ZenType.Body) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(
                            onNext = { focusManager.moveFocus(FocusDirection.Down) }
                        ),
                        trailingIcon = if (cleanUser.isNotEmpty()) {
                            {
                                Icon(
                                    imageVector = ZenIcons.Check,
                                    contentDescription = "Valid name",
                                    tint = ZenColors.AccentMint,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else null,
                        shape = RoundedCornerShape(ConcentricTokens.HeroInnerRadius),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Email (Optional)", style = ZenType.Body) },
                        placeholder = { Text("Labels encrypted vault backups", style = ZenType.Body) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                focusManager.clearFocus()
                                if (canProceed) onContinue(cleanUser, cleanEmail)
                            }
                        ),
                        trailingIcon = if (cleanEmail.isNotEmpty() && isEmailEmptyOrValid) {
                            {
                                Icon(
                                    imageVector = ZenIcons.Check,
                                    contentDescription = "Valid email",
                                    tint = ZenColors.AccentMint,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else null,
                        supportingText = if (!isEmailEmptyOrValid) {
                            {
                                Text(
                                    text = "Enter a valid email like name@domain.com, or leave blank.",
                                    style = ZenType.MicroLabel.copy(color = ZenColors.AccentAmber)
                                )
                            }
                        } else null,
                        shape = RoundedCornerShape(ConcentricTokens.HeroInnerRadius),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = ZenIcons.Shield,
                            contentDescription = null,
                            tint = ZenColors.AccentBlue,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Stored 100% locally on your device. No account or tracking.",
                            style = ZenType.MicroLabel.copy(color = ZenColors.TextSecondary)
                        )
                    }
                }
            }
        }

        // Pinned thumb-zone footer CTA
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(ZenColors.VoidBlack)
                .padding(horizontal = ConcentricTokens.ScreenHorizontalPad, vertical = 14.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .clip(RoundedCornerShape(ConcentricTokens.HeroInnerRadius + 4.dp))
                    .background(ctaBg)
                    .border(
                        width = 1.dp,
                        color = if (canProceed) ZenColors.AccentMint else ZenColors.HairlineMid,
                        shape = RoundedCornerShape(ConcentricTokens.HeroInnerRadius + 4.dp)
                    )
                    .tactilePress(enabled = canProceed, confirmHaptic = true) {
                        onContinue(cleanUser, cleanEmail)
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Continue to Permissions",
                    style = ZenType.ButtonLabel.copy(color = ctaText)
                )
            }
        }
    }
}

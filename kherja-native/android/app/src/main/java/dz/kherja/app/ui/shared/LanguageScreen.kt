package dz.kherja.app.ui.shared

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import dz.kherja.app.R
import dz.kherja.app.data.model.Language
import dz.kherja.app.ui.theme.CardBorderGray
import dz.kherja.app.ui.theme.LightGray
import dz.kherja.app.ui.theme.RoyalBlue
import dz.kherja.app.ui.theme.SecondaryGray
import dz.kherja.app.ui.theme.SoftBlue
import dz.kherja.app.ui.theme.premiumPageBackground
import dz.kherja.app.ui.theme.premiumSoftShadow
import dz.kherja.app.ui.viewmodel.SettingsViewModel

/**
 * Language selection (AR / FR / EN) — premium Phase 3 screen, reached
 * from Settings. There was no standalone screen before: Settings only
 * had an inline radio list.
 *
 * Stitch P07 (Dec 2026): "Choose Your Language" + subtitle, EN/FR/AR
 * rows with their LTR/RTL direction note and a code badge, Continue
 * button at the bottom. The language applies the moment a row is
 * tapped ([SettingsViewModel.setLanguage] persists it in
 * SettingsStore; MainActivity observes the same flow and applies it
 * app-wide via AppCompatDelegate — the activity recreates in the new
 * locale, AR renders RTL). Continue just goes back; tapping a row
 * already switched the language.
 */
@Composable
fun LanguageScreen(settingsVm: SettingsViewModel, navController: NavController) {
    val language by settingsVm.language.collectAsState()
    Column(
        modifier = Modifier.fillMaxSize().premiumPageBackground().padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .premiumSoftShadow(corner = 999.dp)
                    .background(Color.White, CircleShape)
                    .clickable { navController.popBackStack() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = null,
                    tint = Color.Black,
                    modifier = Modifier.size(22.dp)
                )
            }
            Text(
                stringResource(R.string.language_choose_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
            )
            Spacer(modifier = Modifier.size(40.dp))
        }
        Spacer(modifier = Modifier.height(12.dp))
        // Art header: the language globe illustration (Phase 3 asset).
        Image(
            painter = painterResource(R.drawable.bubu_language_globe),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .premiumSoftShadow(corner = 20.dp)
                .clip(RoundedCornerShape(20.dp))
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            stringResource(R.string.language_choose_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 4.dp)
        )
        Text(
            stringResource(R.string.language_choose_sub),
            style = MaterialTheme.typography.bodyMedium,
            color = SecondaryGray,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        BubuCard {
            Language.entries.forEachIndexed { index, lang ->
                val selected = language == lang
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (selected) SoftBlue else Color.Transparent
                        )
                        .clickable { settingsVm.setLanguage(lang) }
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Stitch P07 code badge (EN / FR / AR).
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(
                                if (selected) RoyalBlue else LightGray,
                                RoundedCornerShape(10.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            when (lang) {
                                Language.ARABIC -> "AR"
                                Language.FRENCH -> "FR"
                                Language.ENGLISH -> "EN"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) Color.White else SecondaryGray
                        )
                    }
                    Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(
                            lang.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) RoyalBlue else Color.Unspecified
                        )
                        // Stitch P07 direction note (LTR for EN/FR, RTL for AR).
                        Text(
                            when (lang) {
                                Language.ARABIC -> stringResource(R.string.language_dir_rtl)
                                else -> stringResource(R.string.language_dir_ltr)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryGray
                        )
                    }
                    if (selected) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = RoyalBlue,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                if (index < Language.entries.lastIndex) {
                    HorizontalDivider(color = CardBorderGray)
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        BubuPrimaryButton(
            text = stringResource(R.string.common_continue),
            onClick = { navController.popBackStack() }
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            "The app switches to the new language right away.",
            style = MaterialTheme.typography.bodySmall,
            color = SecondaryGray,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

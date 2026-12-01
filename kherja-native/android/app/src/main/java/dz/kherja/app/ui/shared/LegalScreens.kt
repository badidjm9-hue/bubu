package dz.kherja.app.ui.shared

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.R
import dz.kherja.app.data.model.Language
import dz.kherja.app.ui.theme.KherjaCard
import dz.kherja.app.ui.theme.screenBackground
import dz.kherja.app.ui.viewmodel.LegalViewModel

/**
 * Privacy policy and terms of service screens (GET /privacy, GET /terms).
 * Content is fetched in the user's language (AR/FR/EN) and cached in Room;
 * offline the cached copy is shown and labelled as cached.
 */
@Composable
fun LegalScreen(kind: String, language: Language, legalVm: LegalViewModel) {
    val document by legalVm.document.collectAsState()
    val isCached by legalVm.isCachedCopy.collectAsState()
    val isLoading by legalVm.isLoading.collectAsState()

    LaunchedEffect(kind, language) { legalVm.load(kind, language) }

    Column(
        modifier = Modifier.fillMaxSize().screenBackground().padding(16.dp).verticalScroll(rememberScrollState())
    ) {
        // The cached-copy notice below only makes sense with the offline
        // state visible: the banner sits above the title.
        OfflineBanner()
        Text(
            stringResource(if (kind == "privacy") R.string.legal_privacy_title else R.string.legal_terms_title),
            style = MaterialTheme.typography.headlineSmall
        )
        Spacer(modifier = Modifier.height(8.dp))
        when {
            isLoading && document == null -> Text(stringResource(R.string.legal_loading), color = Color.Gray)
            document == null -> Text(stringResource(R.string.error_generic), color = Color(0xFF85003F))
            else -> {
                if (document!!.updatedAt != null || isCached) {
                    Row {
                        document!!.updatedAt?.let {
                            Text(
                                stringResource(R.string.legal_updated, it),
                                style = MaterialTheme.typography.bodySmall, color = Color.Gray,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                        }
                        if (isCached) {
                            Text(
                                stringResource(R.string.legal_cached),
                                style = MaterialTheme.typography.bodySmall, color = Color.Gray
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
                KherjaCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        document!!.body,
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.5.sp)
                    )
                }
            }
        }
    }
}

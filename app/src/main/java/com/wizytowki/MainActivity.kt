package com.wizytowki

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import com.wizytowki.ui.theme.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.wizytowki.ui.home.DraftCard
import com.wizytowki.ui.contact.AddContactScreen
import com.wizytowki.ui.contact.BrowseScreen
import com.wizytowki.ui.contact.CompanyDetailScreen
import com.wizytowki.ui.contact.CompanyDetailViewModel
import com.wizytowki.ui.contact.ContactDetailScreen
import com.wizytowki.ui.contact.ContactDetailViewModel
import com.wizytowki.ui.contact.EditCompanyScreen
import com.wizytowki.ui.contact.EditCompanyViewModel
import com.wizytowki.ui.contact.EditContactScreen
import com.wizytowki.ui.contact.EditContactViewModel
import com.wizytowki.ui.contact.MergeScreen
import com.wizytowki.ui.contact.MergeViewModel
import com.wizytowki.ui.home.HomeScreen
import com.wizytowki.ui.mycard.MyCardScreen
import com.wizytowki.ui.preview.PreviewScreen
import com.wizytowki.ui.scan.ScanScreen
import com.wizytowki.ui.scan.ScanViewModel
import com.wizytowki.ui.theme.WizytowkiAppTheme
import dagger.hilt.android.AndroidEntryPoint
import com.wizytowki.ui.settings.SettingsScreen
import com.wizytowki.ui.event.ChooseEventScreen
import com.wizytowki.ui.event.EventDetailScreen
import com.wizytowki.ui.event.EventDetailViewModel
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.safeDrawingPadding

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // targetSdk 36 always draws edge to edge (#143): the bars are transparent over the theme's
        // background and the content keeps clear of them and of the keyboard (safe drawing insets).
        enableEdgeToEdge()
        setContent {
            WizytowkiAppTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Box(Modifier.fillMaxSize().safeDrawingPadding()) { WizytowkiNavigation() }
                }
            }
        }
    }
}

/** Route names for the 9 screens; real screens replace the placeholders in later stages. */
object Routes {
    const val HOME = "home"
    const val SCAN = "scan?${ScanViewModel.ARG_RESUME}={${ScanViewModel.ARG_RESUME}}"
    const val PREVIEW = "preview"
    const val DUPLICATE = "duplicate"
    const val CONTACT_DETAIL = "contact_detail/{id}"
    const val COMPANY_DETAIL = "company_detail/{id}"
    const val MERGE = "merge/{id}"
    const val BROWSE = "browse"
    const val CONTACT_EDIT = "contact_edit/{id}"
    const val COMPANY_EDIT = "company_edit/{id}"
    const val CONTACT_NEW = "contact_new"
    const val SETTINGS = "settings"
    const val EVENT_CHOOSE = "event_choose"
    const val EVENT_DETAIL = "event_detail/{id}"
    const val MY_CARD = "my_card"

    fun scan(resume: Boolean = false) = if (resume) "scan?${ScanViewModel.ARG_RESUME}=true" else "scan"
    fun contactDetail(id: Long) = "contact_detail/$id"
    fun companyDetail(id: Long) = "company_detail/$id"
    fun eventDetail(id: Long) = "event_detail/$id"
    fun merge(id: Long) = "merge/$id"
    fun contactEdit(id: Long) = "contact_edit/$id"
    fun companyEdit(id: Long) = "company_edit/$id"
}

private data class NavLink(@StringRes val label: Int, val route: String)

@Composable
fun WizytowkiNavigation() {
    val navController = rememberNavController()

    NavHost(navController = navController, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(
                viewModel = hiltViewModel(),
                onScan = { navController.navigate(Routes.scan()) },
                onResume = { navController.navigate(Routes.scan(resume = true)) },
                onOpenContact = { navController.navigate(Routes.contactDetail(it)) },
                onBrowse = { navController.navigate(Routes.BROWSE) },
                onAddManually = { navController.navigate(Routes.CONTACT_NEW) },
                onSettings = { navController.navigate(Routes.SETTINGS) },
                onChooseEvent = { navController.navigate(Routes.EVENT_CHOOSE) },
                onMyCard = { navController.navigate(Routes.MY_CARD) },
            )
        }
        composable(Routes.MY_CARD) { MyCardScreen(viewModel = hiltViewModel(), onBack = { navController.popBackStack() }) }
        composable(Routes.EVENT_CHOOSE) {
            ChooseEventScreen(
                viewModel = hiltViewModel(),
                onDone = { navController.popBackStack() },
                onBack = { navController.popBackStack() },
            )
        }
        composable(Routes.BROWSE) {
            BrowseScreen(
                viewModel = hiltViewModel(),
                onOpenContact = { navController.navigate(Routes.contactDetail(it)) },
                onOpenCompany = { navController.navigate(Routes.companyDetail(it)) },
                onOpenEvent = { navController.navigate(Routes.eventDetail(it)) },
                onBack = { navController.popBackStack() },
                onScan = { navController.navigate(Routes.scan()) },
            )
        }
        composable(
            Routes.EVENT_DETAIL,
            arguments = listOf(navArgument(EventDetailViewModel.ARG_ID) { type = NavType.LongType }),
        ) {
            EventDetailScreen(
                viewModel = hiltViewModel(),
                onOpenContact = { navController.navigate(Routes.contactDetail(it)) },
                onBack = { navController.popBackStack() },
            )
        }
        composable(
            Routes.SCAN,
            arguments = listOf(navArgument(ScanViewModel.ARG_RESUME) { type = NavType.BoolType; defaultValue = false }),
        ) {
            // Screens "Aparat – przód" and "Aparat – tył" (REQUIREMENTS 8a) share one ViewModel.
            ScanScreen(
                viewModel = hiltViewModel(),
                onCancel = { navController.popBackStack() },
                onDone = { navController.navigate(Routes.PREVIEW) },
            )
        }
        composable(Routes.PREVIEW) {
            PreviewScreen(
                viewModel = hiltViewModel(),
                // New scan from a clean stack: Back from it returns home, not to the previous card.
                onScanNext = {
                    navController.navigate(Routes.scan()) { popUpTo(Routes.HOME) }
                },
                // "X" in the top bar: the same as the system Back.
                onCancel = { navController.popBackStack() },
            )
        }
        // Duplicates are compared on the preview screen (#98); manual merging of saved records is #32.
        composable(Routes.DUPLICATE) { PlaceholderScreen(navController, R.string.screen_duplicate) }
        composable(
            Routes.CONTACT_DETAIL,
            arguments = listOf(navArgument(ContactDetailViewModel.ARG_ID) { type = NavType.LongType }),
        ) {
            ContactDetailScreen(
                viewModel = hiltViewModel(),
                onOpenCompany = { navController.navigate(Routes.companyDetail(it)) },
                onMerge = { navController.navigate(Routes.merge(it)) },
                onEdit = { navController.navigate(Routes.contactEdit(it)) },
                // The card moved to a new contact: show that contact instead of this one.
                onOpenContact = { navController.navigate(Routes.contactDetail(it)) { popUpTo(Routes.HOME) } },
                onBack = { navController.popBackStack() },
            )
        }
        composable(Routes.CONTACT_NEW) {
            AddContactScreen(
                viewModel = hiltViewModel(),
                // The new contact's card replaces the form, so Back returns home.
                onSaved = { id -> navController.navigate(Routes.contactDetail(id)) { popUpTo(Routes.HOME) } },
                onOpenContact = { id -> navController.navigate(Routes.contactDetail(id)) { popUpTo(Routes.HOME) } },
                onCancel = { navController.popBackStack() },
            )
        }
        composable(
            Routes.COMPANY_EDIT,
            arguments = listOf(navArgument(EditCompanyViewModel.ARG_ID) { type = NavType.LongType }),
        ) {
            EditCompanyScreen(viewModel = hiltViewModel(), onDone = { navController.popBackStack() })
        }
        composable(
            Routes.CONTACT_EDIT,
            arguments = listOf(navArgument(EditContactViewModel.ARG_ID) { type = NavType.LongType }),
        ) {
            EditContactScreen(viewModel = hiltViewModel(), onDone = { navController.popBackStack() })
        }
        composable(
            Routes.MERGE,
            arguments = listOf(navArgument(MergeViewModel.ARG_ID) { type = NavType.LongType }),
        ) {
            MergeScreen(
                viewModel = hiltViewModel(),
                onDone = { navController.popBackStack() },
                onCancel = { navController.popBackStack() },
            )
        }
        composable(
            Routes.COMPANY_DETAIL,
            arguments = listOf(navArgument(CompanyDetailViewModel.ARG_ID) { type = NavType.LongType }),
        ) {
            CompanyDetailScreen(
                viewModel = hiltViewModel(),
                onOpenContact = { navController.navigate(Routes.contactDetail(it)) },
                onEdit = { navController.navigate(Routes.companyEdit(it)) },
                onBack = { navController.popBackStack() },
            )
        }
        composable(Routes.SETTINGS) { SettingsScreen(onBack = { navController.popBackStack() }) }
    }
}

@Composable
private fun PlaceholderScreen(
    navController: NavController,
    @StringRes title: Int,
    links: List<NavLink> = emptyList(),
    showBack: Boolean = true,
    subtitle: String? = null,
    header: @Composable () -> Unit = {},
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(title), style = MaterialTheme.typography.headlineMedium)
        Text(subtitle ?: stringResource(R.string.placeholder_note), style = MaterialTheme.typography.bodyMedium)
        header()
        links.forEach { link ->
            Button(onClick = { navController.navigate(link.route) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(link.label))
            }
        }
        if (showBack) {
            OutlinedButton(onClick = { navController.popBackStack() }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.action_back))
            }
        }
    }
}

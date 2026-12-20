package pl.zse.bydgoszcz.elektron.presentation.setup

import pl.zse.bydgoszcz.elektron.presentation.common.theme.glassEdge
import pl.zse.bydgoszcz.elektron.presentation.common.theme.glassFill
import pl.zse.bydgoszcz.elektron.presentation.common.theme.slateBackground
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import pl.zse.bydgoszcz.elektron.presentation.common.theme.LocalSwissColors
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.zse.bydgoszcz.elektron.R

@Composable
fun SetupScreen(viewModel: SetupViewModel = hiltViewModel()) {
    val classes by viewModel.classes.collectAsStateWithLifecycle()
    val loading by viewModel.loading.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()

    val swiss = LocalSwissColors.current
    val cellWidth = 74.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
    Scaffold(modifier = Modifier.slateBackground(), contentColor = swiss.inkPrimary,
        containerColor = androidx.compose.ui.graphics.Color.Transparent) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(cellWidth),
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Image(
                        painter = painterResource(R.drawable.ic_logo),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(swiss.accent),
                        modifier = Modifier.size(40.dp)
                    )
                    Text("Elektron-Vulcan", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Zespół Szkół Elektronicznych w Bydgoszczy",
                        style = MaterialTheme.typography.bodyLarge,
                        color = swiss.inkSecondary
                    )
                    Spacer(Modifier.height(8.dp))
                    when {
                        loading -> {
                            CircularProgressIndicator()
                            Text("Pobieram listę klas…", color = swiss.inkSecondary)
                        }
                        classes.isEmpty() -> {
                            Text(if (error != null) "Nie udało się pobrać listy klas." else "Brak klas do wyświetlenia.")
                            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                            Button(onClick = viewModel::refresh) { Text("Spróbuj ponownie") }
                        }
                        else -> Text("Wybierz klasę", style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(bottom = 6.dp))
                    }
                }
            }
            if (!loading && classes.isNotEmpty()) {
                items(classes, key = { it.id }) { schoolClass ->
                    Surface(
                        onClick = { viewModel.selectClass(schoolClass.id) },
                        shape = MaterialTheme.shapes.small,
                        border = swiss.glassEdge,
                        color = swiss.glassFill
                    ) {
                        Text(
                            text = schoolClass.shortName.ifBlank { schoolClass.fullName },
                            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 6.dp),
                            style = MaterialTheme.typography.titleMedium,
                            color = swiss.inkPrimary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        TextButton(onClick = viewModel::refresh) { Text("Odśwież listę") }
                        Text("Klasę możesz później zmienić w menu Więcej.",
                            style = MaterialTheme.typography.bodyMedium, color = swiss.inkSecondary,
                            textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

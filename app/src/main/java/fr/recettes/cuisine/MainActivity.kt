package fr.recettes.cuisine

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat

class MainActivity : ComponentActivity() {
    private val model: AppModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) model.start()
        setContent {
            AppTheme(model.style) {
                LaunchedEffect(model.style) {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !model.style.dark
                        isAppearanceLightNavigationBars = !model.style.dark
                    }
                }
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    LaunchedEffect(model.notice) {
                        model.notice?.let { Toast.makeText(this@MainActivity, it, Toast.LENGTH_LONG).show() }
                        model.notice = null
                    }
                    val listState = rememberLazyGridState()
                    val recipe = model.current
                    val draft = model.draft
                    when {
                        draft != null -> EditScreen(model, draft)
                        recipe != null -> {
                            BackHandler { model.close() }
                            ViewerScreen(model, recipe)
                        }
                        model.showSettings -> {
                            BackHandler { model.showSettings = false }
                            SettingsScreen(model)
                        }
                        model.folders.isEmpty() -> SetupScreen(model)
                        else -> {
                            BackHandler(model.query.isNotEmpty() || model.category != null || model.favoritesOnly) {
                                model.query = ""
                                model.category = null
                                model.favoritesOnly = false
                            }
                            HomeScreen(model, listState)
                        }
                    }
                }
            }
        }
    }
}

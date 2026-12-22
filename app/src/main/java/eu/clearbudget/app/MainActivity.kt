package eu.clearbudget.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import eu.clearbudget.app.ui.theme.ClearBudgetTheme
import eu.clearbudget.app.ui.theme.clearColors

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            ClearBudgetTheme {
                Box(Modifier.fillMaxSize().background(clearColors.page))
            }
        }
    }
}

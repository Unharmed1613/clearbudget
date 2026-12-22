package eu.clearbudget.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import eu.clearbudget.app.ui.ClearBudgetApp
import eu.clearbudget.app.ui.Messages
import eu.clearbudget.app.ui.theme.ClearBudgetTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            ClearBudgetTheme { ClearBudgetApp() }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // Closed for good, not just turned: an old "Undo" must not come back with the next start.
        if (isFinishing) Messages.clear()
    }
}

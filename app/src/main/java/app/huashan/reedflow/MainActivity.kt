package app.huashan.reedflow

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.huashan.reedflow.ui.home.ReedFlowHomeScreen
import app.huashan.reedflow.ui.theme.ReedFlowTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ReedFlowTheme {
                ReedFlowHomeScreen()
            }
        }
    }
}

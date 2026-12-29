package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.navigation.PhoneGuardApp
import com.example.ui.theme.PhoneGuardTheme
import com.example.ui.viewmodel.PhoneGuardViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            PhoneGuardTheme {
                val phoneGuardViewModel: PhoneGuardViewModel = viewModel()
                PhoneGuardApp(viewModel = phoneGuardViewModel)
            }
        }
    }
}

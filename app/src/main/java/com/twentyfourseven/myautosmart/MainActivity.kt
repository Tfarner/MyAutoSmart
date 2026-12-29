package com.twentyfourseven.myautosmart

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.twentyfourseven.myautosmart.ui.AppNav
import com.twentyfourseven.myautosmart.ui.theme.MyAutoSmartTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as MyAutoSmartApp
        setContent { MyAutoSmartTheme { AppNav(app) } }
    }
}

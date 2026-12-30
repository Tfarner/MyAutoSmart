package com.twentyfourseven.myautosmart.ui

import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import com.twentyfourseven.myautosmart.MyAutoSmartApp
import com.twentyfourseven.myautosmart.ui.screens.*

@Composable fun AppNav(app: MyAutoSmartApp) {
    val vm: AppViewModel = viewModel(factory = AppViewModel.factory(app))
    val ack by vm.acknowledged.collectAsStateWithLifecycle()
    if (ack == null) return // loading DataStore
    val nav = rememberNavController()
    val idArg = listOf(navArgument("id") { type = NavType.LongType })
    NavHost(nav, startDestination = if (ack == true) "home" else "safety") {
        composable("safety") { SafetyScreen(alreadyAcked = ack == true) { vm.acknowledge(); nav.navigate("home") { popUpTo("safety") { inclusive = true } } } }
        composable("home") { HomeScreen(vm, onVehicle = { nav.navigate("vehicle/$it") }, onOcr = { nav.navigate("ocr") }, onSafety = { nav.navigate("safety") }) }
        composable("vehicle/{id}", idArg) { val id = it.arguments!!.getLong("id")
            VehicleScreen(vm, id, onModule = { m -> nav.navigate("module/$m") }, onKeys = { nav.navigate("keys/$id") }, onProcedures = { nav.navigate("procedures/$id") }) }
        composable("module/{id}", idArg) { PinoutScreen(vm, it.arguments!!.getLong("id")) }
        composable("keys/{id}", idArg) { KeyBlanksScreen(vm, it.arguments!!.getLong("id")) }
        composable("procedures/{id}", idArg) { ProceduresScreen(vm, it.arguments!!.getLong("id")) }
        composable("ocr") { EcuScanScreen(vm, onModule = { m -> nav.navigate("module/$m") }) }
    }
}

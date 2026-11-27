package com.example.techcorpapp

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.example.techcorpapp.ui.theme.TechCorpAppTheme
import com.example.techcorpapp.ui.viewmodel.TechCorpViewModel

class LoginFragment : Fragment() {
    private val vm: TechCorpViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = ComposeView(requireContext()).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent {
            TechCorpAppTheme {
                val state by vm.uiState.collectAsState()
                val estaLogueado = state.usuarioActual != null
                if (estaLogueado) {
                    LaunchedEffect(estaLogueado) {
                        vm.navegarA("Inicio")
                    }
                    VistaInicio(
                        correoUsuario = state.usuarioActual?.email,
                        perfilUsuario = state.perfilUsuario,
                        onNavegar = { vm.navegarA(it) }
                    )
                } else {
                    VistaLogin(
                        vm = vm,
                        usuarioActualEmail = null,
                        avisoRutaProtegida = state.avisoRutaProtegida
                    )
                }
            }
        }
    }
}
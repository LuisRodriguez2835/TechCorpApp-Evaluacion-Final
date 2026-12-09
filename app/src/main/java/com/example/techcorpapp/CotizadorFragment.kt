package com.example.techcorpapp

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.example.techcorpapp.ui.theme.TechCorpAppTheme
import com.example.techcorpapp.ui.viewmodel.TechCorpViewModel

class CotizadorFragment : Fragment() {
    private val vm: TechCorpViewModel by activityViewModels()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                TechCorpAppTheme {
                    val state by vm.uiState.collectAsState()
                    val uidActivo = state.perfilUsuario?.uid
                        ?.takeIf { it.isNotBlank() }
                        ?: state.usuarioActual?.uid.orEmpty()

                    VistaCotizador(
                        vm = vm,
                        tasaUsdPorPen = state.tasaUsdPorPen,
                        correoInicial = state.perfilUsuario?.correo ?: state.usuarioActual?.email.orEmpty(),
                        nombreInicial = state.perfilUsuario?.nombre.orEmpty(),
                        historial = state.historialCotizaciones,
                        usuarioActualUid = uidActivo
                    )
                }
            }
        }
}
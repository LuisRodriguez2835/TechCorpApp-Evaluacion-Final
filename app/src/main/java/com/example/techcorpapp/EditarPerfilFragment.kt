package com.example.techcorpapp

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.example.techcorpapp.ui.theme.TechCorpAppTheme
import com.example.techcorpapp.ui.viewmodel.TechCorpViewModel

class EditarPerfilFragment : Fragment() {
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
                val fotoBitmap = remember(state.perfilUsuario?.fotoBase64) {
                    base64AImageBitmap(state.perfilUsuario?.fotoBase64.orEmpty())
                }
                VistaEditarPerfil(
                    vm = vm,
                    perfilUsuario = state.perfilUsuario,
                    correoActual = state.usuarioActual?.email.orEmpty(),
                    fotoBitmap = fotoBitmap
                )
            }
        }
    }
}
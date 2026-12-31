package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Portuguese text for the keyboard's own drawers (clipboard, emoji, GIF), keyed by the English
 * string the drawer code already carries. Portugal and Brazil share most of it; the words that
 * differ ("ecrã" / "tela", "transferir" / "baixar"...) have their own Brazilian version.
 * Anything missing falls back to the English text.
 */
final class PortugueseUi {
    private PortugueseUi() {}

    private static final Map<String, String> TEXT = new HashMap<>();
    private static final Map<String, String> BRAZIL = new HashMap<>();
    static {
        TEXT.put("Screenshot copied — paste it here", "Captura de ecrã copiada — cole-a aqui");
        TEXT.put("Delete", "Eliminar");
        TEXT.put("Screenshot", "Captura de ecrã");
        TEXT.put("Incognito mode is on\nClipboard is hidden and nothing new is being saved", "O modo de navegação anónima está ativo\nA área de transferência está oculta e nada de novo está a ser guardado");
        TEXT.put("Nothing copied yet", "Ainda não copiou nada");
        TEXT.put("Unpin", "Desafixar");
        TEXT.put("Pin", "Afixar");
        TEXT.put("Expand", "Expandir");
        TEXT.put("Collapse", "Reduzir");
        TEXT.put("Search KLIPY...", "Pesquisar no KLIPY...");
        TEXT.put("Search emoji...", "Pesquisar emoji...");
        TEXT.put("No emoji found", "Nenhum emoji encontrado");
        TEXT.put("Undo", "Anular");
        TEXT.put("No recent emojis yet", "Ainda não há emojis recentes");
        TEXT.put("No recent GIFs yet", "Ainda não há GIFs recentes");
        TEXT.put("No recent kaomoji yet", "Ainda não há kaomojis recentes");
        TEXT.put("  •  Long-press any emoji to delete it", "  •  Mantenha premido um emoji para o eliminar");
        TEXT.put("  •  Long-press any GIF to delete it", "  •  Mantenha premido um GIF para o eliminar");
        TEXT.put("Loading...", "A carregar...");
        TEXT.put("Couldn't load: ", "Não foi possível carregar: ");
        TEXT.put("No results", "Sem resultados");
        TEXT.put("Recently used", "Usados recentemente");
        TEXT.put("Search results", "Resultados da pesquisa");
        TEXT.put("Trending now", "Em destaque agora");
        TEXT.put("This app doesn't allow sending GIFs here", "Esta aplicação não permite enviar GIFs aqui");
        TEXT.put("This app doesn't allow sending screenshots here", "Esta aplicação não permite enviar capturas de ecrã aqui");
        TEXT.put("Couldn't load GIF", "Não foi possível carregar o GIF");
        TEXT.put("Couldn't load the sticker", "Não foi possível carregar o sticker");
        TEXT.put("Microphone permission is needed", "É necessária autorização para o microfone");
        TEXT.put("No internet connection for voice typing", "Sem ligação à Internet para a escrita por voz");
        TEXT.put("Listening… tap to pause", "Toque para pausar");
        TEXT.put("Paused. Tap to continue", "Em pausa. Toque para continuar");
        TEXT.put("Voice typing failed", "A escrita por voz falhou");
        TEXT.put("Voice typing isn't available on this device", "A escrita por voz não está disponível neste dispositivo");
        TEXT.put("GIF copied — paste it here", "GIF copiado — cole-o aqui");
        TEXT.put("Text editing", "Edição de texto");
        TEXT.put("Shortcuts", "Atalhos");
        TEXT.put("Incognito mode", "Modo de navegação anónima");
        TEXT.put("Share", "Partilhar");
        TEXT.put("Stickers", "Autocolantes");
        TEXT.put("My stickers", "Os meus autocolantes");
        TEXT.put("  •  Long-press your sticker to delete it", "  •  Mantenha premido o seu autocolante para o eliminar");
        TEXT.put("New sticker", "Novo autocolante");
        TEXT.put("Type your sticker's words...", "Escreva as palavras do autocolante...");
        TEXT.put("Tap to change color", "Toque para mudar a cor");
        TEXT.put("My sticker", "O meu autocolante");
        TEXT.put("  •  Long-press any sticker to delete it", "  •  Mantenha premido um autocolante para o eliminar");
        TEXT.put("All stickers", "Todos os autocolantes");
        TEXT.put("This app doesn't allow sending stickers here", "Esta aplicação não permite enviar autocolantes aqui");
        TEXT.put("Preferences", "Preferências");
        TEXT.put("Settings", "Configurações");
        TEXT.put("Emoji", "Emoji");
        TEXT.put("Clipboard", "Área de transferência");
        TEXT.put("Classic", "Clássicos");
        TEXT.put("Smiling", "Sorrisos");
        TEXT.put("Love", "Amor");
        TEXT.put("Hugging", "Abraços");
        TEXT.put("Flexing", "Força");
        TEXT.put("Animals", "Animais");
        TEXT.put("Sad", "Tristes");
        TEXT.put("Angry", "Zangados");
        TEXT.put("Surprised", "Surpresos");
        TEXT.put("Shrug", "Sei lá");
        TEXT.put("One-handed", "Uma mão");
        TEXT.put("Resize", "Redimensionar");
        TEXT.put("Themes", "Temas");
        TEXT.put("Languages", "Idiomas");
        TEXT.put("Tap + or − to pick the bar's tools", "Toque em + ou − para escolher as ferramentas da barra");
        TEXT.put("The bar is full; remove a tool first", "A barra está cheia; remova uma ferramenta primeiro");
        TEXT.put("Select", "Selecionar");
        TEXT.put("Select all", "Selecionar tudo");
        TEXT.put("Copy", "Copiar");
        TEXT.put("Paste", "Colar");

        BRAZIL.put("Incognito mode", "Modo anônimo");
        BRAZIL.put("Share", "Compartilhar");
        BRAZIL.put("Stickers", "Figurinhas");
        BRAZIL.put("My stickers", "Minhas figurinhas");
        BRAZIL.put("  •  Long-press your sticker to delete it", "  •  Toque e segure sua figurinha para excluí-la");
        BRAZIL.put("New sticker", "Nova figurinha");
        BRAZIL.put("Type your sticker's words...", "Digite as palavras da figurinha...");
        BRAZIL.put("Tap to change color", "Toque para mudar a cor");
        BRAZIL.put("My sticker", "Minha figurinha");
        BRAZIL.put("  •  Long-press any sticker to delete it", "  •  Toque e segure uma figurinha para excluí-la");
        BRAZIL.put("All stickers", "Todas as figurinhas");
        BRAZIL.put("This app doesn't allow sending stickers here", "Este app não permite enviar figurinhas aqui");
        BRAZIL.put("Screenshot copied — paste it here", "Captura de tela copiada — cole aqui");
        BRAZIL.put("Delete", "Excluir");
        BRAZIL.put("Screenshot", "Captura de tela");
        BRAZIL.put("Incognito mode is on\nClipboard is hidden and nothing new is being saved", "O modo anônimo está ativado\nA área de transferência está oculta e nada novo está sendo salvo");
        BRAZIL.put("Nothing copied yet", "Nada copiado ainda");
        BRAZIL.put("Unpin", "Desafixar");
        BRAZIL.put("Pin", "Fixar");
        BRAZIL.put("Collapse", "Recolher");
        BRAZIL.put("Undo", "Desfazer");
        BRAZIL.put("No recent emojis yet", "Nenhum emoji recente ainda");
        BRAZIL.put("No recent GIFs yet", "Nenhum GIF recente ainda");
        BRAZIL.put("No recent kaomoji yet", "Nenhum kaomoji recente ainda");
        BRAZIL.put("  •  Long-press any emoji to delete it", "  •  Toque e segure um emoji para excluí-lo");
        BRAZIL.put("  •  Long-press any GIF to delete it", "  •  Toque e segure um GIF para excluí-lo");
        BRAZIL.put("Loading...", "Carregando...");
        BRAZIL.put("Trending now", "Em alta agora");
        BRAZIL.put("This app doesn't allow sending GIFs here", "Este app não permite enviar GIFs aqui");
        BRAZIL.put("This app doesn't allow sending screenshots here", "Este app não permite enviar capturas de tela aqui");
        BRAZIL.put("Microphone permission is needed", "É necessária a permissão do microfone");
        BRAZIL.put("No internet connection for voice typing", "Sem conexão com a internet para a digitação por voz");
        BRAZIL.put("Voice typing failed", "A digitação por voz falhou");
        BRAZIL.put("Voice typing isn't available on this device", "A digitação por voz não está disponível neste dispositivo");
        BRAZIL.put("GIF copied — paste it here", "GIF copiado — cole aqui");
    }

    /** Portuguese for the given English drawer text (Brazilian wording when brazil is true), or
     *  the English text itself if not translated yet. */
    static String get(String english, boolean brazil) {
        if (brazil) {
            String br = BRAZIL.get(english);
            if (br != null) return br;
        }
        String pt = TEXT.get(english);
        return pt != null ? pt : english;
    }

    static final String[] EMOJI_CATEGORIES = {
        "Usados recentemente",
        "Rostos e emoções",
        "Pessoas e corpo",
        "Natureza e eventos",
        "Animais",
        "Comida e bebida",
        "Viagens e locais",
        "Símbolos e bandeiras"
    };

    static final String[] EMOJI_CATEGORIES_BRAZIL = {
        "Usados recentemente",
        "Rostos e emoções",
        "Pessoas e corpo",
        "Natureza e eventos",
        "Animais",
        "Comida e bebida",
        "Viagens e lugares",
        "Símbolos e bandeiras"
    };
}

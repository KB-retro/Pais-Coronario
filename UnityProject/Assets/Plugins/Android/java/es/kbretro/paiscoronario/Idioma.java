package es.kbretro.paiscoronario;

import android.content.Context;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Selector e intérprete de idiomas para el lanzador, menús y el juego (Crow Country I2Languages).
 *  Índices I2 exactos extraídos de resources.assets:
 *  0=English, 1=French, 2=German, 3=Spanish, 4=Portuguese (Brazil),
 *  5=Italian, 6=Japanese, 7=Korean, 8=Chinese (Simplified), 9=Chinese (Traditional). */
final class Idioma {
    static final int AUTO = 0;
    static final int EN = 0;
    static final int FR = 1;
    static final int DE = 2;
    static final int ES = 3;
    static final int PT_BR = 4;
    static final int IT = 5;
    static final int JA = 6;
    static final int KO = 7;
    static final int ZH_CN = 8;
    static final int ZH_TW = 9;

    static final String[] NOMBRES_IDIOMAS = {
        "English",
        "Français",
        "Deutsch",
        "Español",
        "Português (BR)",
        "Italiano",
        "日本語",
        "한국어",
        "简体中文",
        "繁體中文"
    };

    private static final Map<String, String[]> TABLA = new HashMap<>();

    private static void p(String es, String en, String fr, String de, String pt,
                          String it, String ja, String ko, String zhCn, String zhTw) {
        TABLA.put(es, new String[] { en, fr, de, es, pt, it, ja, ko, zhCn, zhTw });
    }

    static {
        // General / comunes
        p("Auto", "Auto", "Auto", "Auto", "Auto", "Auto", "自動", "자동", "自动", "自動");
        p("No", "No", "Non", "Nein", "Não", "No", "いいえ", "아니요", "否", "否");
        p("Sí", "Yes", "Oui", "Ja", "Sim", "Sì", "はい", "예", "是", "是");
        p("Off", "Off", "Off", "Aus", "Off", "Off", "オフ", "끄기", "关", "關");
        p("Desactivado", "Off", "Désactivé", "Aus", "Desativado", "Disattivato", "オフ", "끄기", "关闭", "關閉");
        p("Desactivados", "Off", "Désactivés", "Aus", "Desativados", "Disattivati", "オフ", "끄기", "关闭", "關閉");
        p("Original", "Original", "Original", "Original", "Original", "Originale", "オリジナル", "원본", "原版", "原版");
        p("Cancelar", "Cancel", "Annuler", "Abbrechen", "Cancelar", "Annulla", "キャンセル", "취소", "取消", "取消");
        p("Aceptar", "OK", "OK", "OK", "OK", "OK", "OK", "확인", "确定", "確定");
        p("Guardar", "Save", "Sauver", "Speichern", "Salvar", "Salva", "保存", "저장", "保存", "儲存");
        p("Restablecer", "Reset", "Réinit.", "Zurücksetzen", "Redefinir", "Ripristina", "リセット", "초기화", "重置", "重設");
        p("Volver", "Back", "Retour", "Zurück", "Voltar", "Indietro", "戻る", "뒤로", "返回", "返回");
        p("✕ Volver", "✕ Back", "✕ Retour", "✕ Zurück", "✕ Voltar", "✕ Indietro", "✕ 戻る", "✕ 뒤로", "✕ 返回", "✕ 返回");
        p("↩  Volver", "↩  Back", "↩  Retour", "↩  Zurück", "↩  Voltar", "↩  Indietro", "↩  戻る", "↩  뒤로", "↩  返回", "↩  返回");
        p("Ⓑ Saltar", "Ⓑ Skip", "Ⓑ Passer", "Ⓑ Überspringen", "Ⓑ Pular", "Ⓑ Salta", "Ⓑ スキップ", "Ⓑ 건너뛰기", "Ⓑ 跳过", "Ⓑ 跳過");

        // Lanzador principal
        p("Jugar", "Play", "Jouer", "Spielen", "Jogar", "Gioca", "プレイ", "플레이", "开始游戏", "開始遊戲");
        p("Inicio rápido", "Quick Start", "Reprise rapide", "Schnellstart", "Início rápido", "Avvio rapido", "クイックスタート", "빠른 시작", "快速开始", "快速開始");
        p("Opciones", "Options", "Options", "Optionen", "Opções", "Opzioni", "オプション", "설정", "选项", "選項");
        p("Calidad gráfica", "Graphics", "Graphismes", "Grafik", "Gráficos", "Grafica", "画質設定", "그래픽", "画质设置", "畫質設定");
        p("Backup de partidas", "Save Backup", "Sauvegardes", "Spielstand-Backup", "Backup de saves", "Backup salvataggi", "セーブバックアップ", "세이브 백업", "存档备份", "存檔備份");
        p("Salir", "Exit", "Quitter", "Beenden", "Sair", "Esci", "終了", "종료", "退出", "退出");
        p("Inicio rápido (sin partidas)", "Quick Start (no saves)", "Reprise rapide (aucune sauvegarde)", "Schnellstart (keine Saves)", "Início rápido (sem saves)", "Avvio rapido (nessun salvataggio)", "クイックスタート（セーブなし）", "빠른 시작 (세이브 없음)", "快速开始（无存档）", "快速開始（無存檔）");
        p("Último guardado", "Latest Save", "Dernière sauvegarde", "Letzter Spielstand", "Último save", "Ultimo salvataggio", "最新セーブ", "최근 세이브", "最新存档", "最新存檔");
        p("Guardado rápido", "Quick Save", "Sauvegarde rapide", "Schnellspeichern", "Save rápido", "Salvataggio rapido", "クイックセーブ", "빠른 저장", "快速存档", "快速存檔");
        p("Ranura", "Slot", "Emplacement", "Slot", "Slot", "Slot", "スロット", "슬롯", "槽位", "槽位");
        p("Vacía", "Empty", "Vide", "Leer", "Vazio", "Vuoto", "空き", "비어 있음", "空", "空");
        p("¿Quieres salir?", "Quit launcher?", "Quitter ?", "Beenden?", "Deseja sair?", "Vuoi uscire?", "終了しますか？", "종료할까요?", "确定退出？", "確定退出？");
        p("Se cerrará el lanzador de Crow Country.", "The Crow Country launcher will close.", "Le lanceur de Crow Country va se fermer.", "Der Crow Country-Launcher wird geschlossen.", "O lançador de Crow Country será fechado.", "Il launcher di Crow Country verrà chiuso.", "Crow Country ランチャーを閉じます。", "Crow Country 런처를 종료합니다.", "将关闭 Crow Country 启动器。", "將關閉 Crow Country 啟動器。");
        p("◀ ▶ elegir  ·  Ⓐ confirmar  ·  Ⓑ cancelar",
                "◀ ▶ select  ·  Ⓐ confirm  ·  Ⓑ cancel",
                "◀ ▶ choisir  ·  Ⓐ valider  ·  Ⓑ annuler",
                "◀ ▶ wählen  ·  Ⓐ bestätigen  ·  Ⓑ abbrechen",
                "◀ ▶ escolher  ·  Ⓐ confirmar  ·  Ⓑ cancelar",
                "◀ ▶ scegli  ·  Ⓐ conferma  ·  Ⓑ annulla",
                "◀ ▶ 選択  ·  Ⓐ 決定  ·  Ⓑ キャンセル",
                "◀ ▶ 선택  ·  Ⓐ 확인  ·  Ⓑ 취소",
                "◀ ▶ 选择  ·  Ⓐ 确认  ·  Ⓑ 取消",
                "◀ ▶ 選擇  ·  Ⓐ 確認  ·  Ⓑ 取消");
        p("No hay partida guardada todavía — abriendo menú principal",
                "No saved game yet — opening main menu",
                "Aucune sauvegarde pour l'instant — ouverture du menu",
                "Noch kein Spielstand — öffne Hauptmenü",
                "Ainda não há save — abrindo menu principal",
                "Nessun salvataggio — apertura menu principale",
                "セーブデータがありません。メニューを開きます",
                "저장된 게임이 없습니다 — 메인 메뉴를 엽니다",
                "暂无存档 — 正在打开主菜单",
                "尚無存檔 — 正在開啟主選單");
        p("Importar Crow Country (PC)", "Import Crow Country (PC)", "Importer Crow Country (PC)", "Crow Country (PC) importieren", "Importar Crow Country (PC)", "Importa Crow Country (PC)", "Crow Country (PC) をインポート", "Crow Country (PC) 가져오기", "导入 Crow Country (PC)", "匯入 Crow Country (PC)");
        p("Actualizar datos OBB", "Update OBB data", "Mettre à jour l'OBB", "OBB-Daten aktualisieren", "Atualizar dados OBB", "Aggiorna dati OBB", "OBBデータを更新", "OBB 데이터 업데이트", "更新 OBB 数据", "更新 OBB 資料");
        p("Elegir .zip", "Choose .zip", "Choisir .zip", ".zip wählen", "Escolher .zip", "Scegli .zip", ".zip を選択", ".zip 선택", "选择 .zip", "選擇 .zip");
        p("Elegir carpeta", "Choose folder", "Choisir dossier", "Ordner wählen", "Escolher pasta", "Scegli cartella", "フォルダを選択", "폴더 선택", "选择文件夹", "選擇資料夾");
        p("No se pudo importar", "Import failed", "Échec de l'importation", "Import fehlgeschlagen", "Falha ao importar", "Importazione fallita", "インポート失敗", "가져오기 실패", "导入失败", "匯入失敗");
        p("No se pudo iniciar el juego", "Could not launch game", "Impossible de lancer le jeu", "Spiel konnte nicht gestartet werden", "Não foi possível iniciar o jogo", "Impossibile avviare il gioco", "ゲームを起動できません", "게임을 실행할 수 없습니다", "无法启动游戏", "無法啟動遊戲");
        p("Esta nueva versión necesita actualizar los datos OBB desde tu archivo Crow Country.zip o carpeta de PC. Tus partidas y logros se conservarán.",
                "This update needs to rebuild the OBB data from your Crow Country.zip or PC folder. Your saves and achievements will be kept.",
                "Cette mise à jour doit régénérer les données OBB depuis votre Crow Country.zip ou dossier PC. Vos sauvegardes et succès sont conservés.",
                "Dieses Update muss die OBB-Daten aus deiner Crow Country.zip oder dem PC-Ordner aktualisieren. Spielstände und Erfolge bleiben erhalten.",
                "Esta atualização precisa reconstruir os dados OBB do seu Crow Country.zip ou pasta de PC. Seus saves e conquistas serão mantidos.",
                "Questo aggiornamento deve rigenerare i dati OBB da Crow Country.zip o dalla cartella PC. Salvataggi e trofei saranno mantenuti.",
                "この更新では Crow Country.zip または PC フォルダから OBB を再構築する必要があります。セーブと実績は保持されます。",
                "이 업데이트는 Crow Country.zip 또는 PC 폴더에서 OBB 데이터를 다시 생성해야 합니다. 세이브와 업적은 유지됩니다.",
                "此更新需要从你的 Crow Country.zip 或 PC 文件夹重建 OBB 数据。你的存档和成就将会保留。",
                "此更新需要從你的 Crow Country.zip 或 PC 資料夾重建 OBB 資料。你的存檔與成就將會保留。");
        p("Selecciona directamente tu archivo Crow Country.zip (sin descomprimir), o una carpeta ya descomprimida que contenga Crow Country_Data. Se importa una sola vez.",
                "Select your Crow Country.zip directly (no need to unzip), or an extracted folder containing Crow Country_Data. Only needed once.",
                "Sélectionnez directement votre Crow Country.zip (sans décompresser), ou un dossier contenant Crow Country_Data. Une seule fois suffit.",
                "Wähle direkt deine Crow Country.zip (ohne Entpacken) oder einen Ordner mit Crow Country_Data. Nur einmal nötig.",
                "Selecione diretamente seu Crow Country.zip (sem descompactar), ou uma pasta contendo Crow Country_Data. Só precisa fazer uma vez.",
                "Seleziona direttamente Crow Country.zip (senza estrarre), o una cartella contenente Crow Country_Data. Solo una volta.",
                "Crow Country.zip をそのまま選択するか、Crow Country_Data を含むフォルダを選択してください。初回のみ必要です。",
                "Crow Country.zip 파일을 그대로 선택하거나 Crow Country_Data가 포함된 폴더를 선택하세요. 한 번만 하면 됩니다.",
                "请直接选择你的 Crow Country.zip（无需解压），或包含 Crow Country_Data 的文件夹。只需导入一次。",
                "請直接選擇你的 Crow Country.zip（無需解壓），或包含 Crow Country_Data 的資料夾。只需匯入一次。");

        // Opciones / pestañas
        p("Juego", "Game", "Jeu", "Spiel", "Jogo", "Gioco", "ゲーム", "게임", "游戏", "遊戲");
        p("Sistema", "System", "Système", "System", "Sistema", "Sistema", "システム", "시스템", "系统", "系統");
        p("🎵  Elegir música del lanzador (.mp3 / .ogg)",
                "🎵  Choose launcher music (.mp3 / .ogg)",
                "🎵  Choisir la musique (.mp3 / .ogg)",
                "🎵  Launcher-Musik wählen (.mp3 / .ogg)",
                "🎵  Escolher música (.mp3 / .ogg)",
                "🎵  Scegli musica (.mp3 / .ogg)",
                "🎵  ランチャー音楽を選択 (.mp3 / .ogg)",
                "🎵  런처 음악 선택 (.mp3 / .ogg)",
                "🎵  选择启动器音乐 (.mp3 / .ogg)",
                "🎵  選擇啟動器音樂 (.mp3 / .ogg)");
        p("✓ Música del lanzador actualizada",
                "✓ Launcher music updated",
                "✓ Musique mise à jour",
                "✓ Launcher-Musik aktualisiert",
                "✓ Música atualizada",
                "✓ Musica aggiornata",
                "✓ ランチャー音楽を更新しました",
                "✓ 런처 음악이 업데이트되었습니다",
                "✓ 启动器音乐已更新",
                "✓ 啟動器音樂已更新");
        p("Imagen", "Display", "Image", "Bild", "Imagem", "Immagine", "映像", "화면", "画面", "畫面");
        p("Controles", "Controls", "Contrôles", "Steuerung", "Controles", "Controlli", "操作", "조작", "控制", "控制");
        p("Trucos", "Cheats", "Triche", "Cheats", "Trapaças", "Trucchi", "チート", "치트", "作弊", "作弊");
        p("Créditos", "Credits", "Crédits", "Credits", "Créditos", "Crediti", "クレジット", "크레딧", "鸣谢", "製作名單");
        p("Ⓐ / ◀ ▶ cambiar  ·  L1 / R1 sección  ·  Ⓑ volver",
                "Ⓐ / ◀ ▶ change  ·  L1 / R1 tab  ·  Ⓑ back",
                "Ⓐ / ◀ ▶ changer  ·  L1 / R1 onglet  ·  Ⓑ retour",
                "Ⓐ / ◀ ▶ ändern  ·  L1 / R1 Tab  ·  Ⓑ zurück",
                "Ⓐ / ◀ ▶ alterar  ·  L1 / R1 aba  ·  Ⓑ voltar",
                "Ⓐ / ◀ ▶ cambia  ·  L1 / R1 scheda  ·  Ⓑ indietro",
                "Ⓐ / ◀ ▶ 変更  ·  L1 / R1 タブ  ·  Ⓑ 戻る",
                "Ⓐ / ◀ ▶ 변경  ·  L1 / R1 탭  ·  Ⓑ 뒤로",
                "Ⓐ / ◀ ▶ 更改  ·  L1 / R1 切换  ·  Ⓑ 返回",
                "Ⓐ / ◀ ▶ 更改  ·  L1 / R1 切換  ·  Ⓑ 返回");
        p("Idioma", "Language", "Langue", "Sprache", "Idioma", "Lingua", "言語", "언어", "语言", "語言");
        p("Música del lanzador", "Launcher music", "Musique du lanceur", "Launcher-Musik", "Música do lançador", "Musica del launcher", "ランチャー音楽", "런처 음악", "启动器音乐", "啟動器音樂");
        p("Contador de FPS", "FPS counter", "Compteur FPS", "FPS-Zähler", "Contador de FPS", "Contatore FPS", "FPSカウンター", "FPS 표시", "帧率显示", "幀率顯示");
        p("Logros", "Achievements", "Succès", "Erfolge", "Conquistas", "Obiettivi", "実績", "업적", "成就", "成就");
        p("📁  Importar datos de PC (.zip / carpeta)",
                "📁  Import PC data (.zip / folder)",
                "📁  Importer données PC (.zip / dossier)",
                "📁  PC-Daten importieren (.zip / Ordner)",
                "📁  Importar dados de PC (.zip / pasta)",
                "📁  Importa dati PC (.zip / cartella)",
                "📁  PCデータをインポート (.zip / フォルダ)",
                "📁  PC 데이터 가져오기 (.zip / 폴더)",
                "📁  导入 PC 数据（.zip / 文件夹）",
                "📁  匯入 PC 資料（.zip / 資料夾）");
        p("Restablecer esta sección", "Reset this tab", "Réinitialiser cet onglet", "Tab zurücksetzen", "Redefinir esta seção", "Ripristina sezione", "このタブをリセット", "이 탭 초기화", "重置此页", "重設此頁");
        p("✓ Ajustes restablecidos", "✓ Settings reset", "✓ Réglages réinitialisés", "✓ Einstellungen zurückgesetzt", "✓ Ajustes redefinidos", "✓ Impostazioni ripristinate", "✓ 設定をリセットしました", "✓ 설정이 초기화되었습니다", "✓ 设置已重置", "✓ 設定已重設");

        // Imagen
        p("Filtro original del juego", "Original game filter", "Filtre original du jeu", "Original-Spielfilter", "Filtro original do jogo", "Filtro originale", "ゲーム標準フィルター", "원본 게임 필터", "游戏原版滤镜", "遊戲原版濾鏡");
        p("No (HD nativo)", "No (Native HD)", "Non (HD natif)", "Nein (Natives HD)", "Não (HD nativo)", "No (HD nativo)", "いいえ (HD)", "아니요 (HD)", "否（原生高清）", "否（原生高畫質）");
        p("Sí (Retro 416p)", "Yes (Retro 416p)", "Oui (Rétro 416p)", "Ja (Retro 416p)", "Sim (Retro 416p)", "Sì (Retro 416p)", "はい (レトロ 416p)", "예 (레트로 416p)", "是（复古 416p）", "是（復古 416p）");
        p("No (HD)", "No (HD)", "Non (HD)", "Nein (HD)", "Não (HD)", "No (HD)", "いいえ (HD)", "아니요 (HD)", "否 (HD)", "否 (HD)");
        p("Sí (Retro)", "Yes (Retro)", "Oui (Rétro)", "Ja (Retro)", "Sim (Retro)", "Sì (Retro)", "はい (レトロ)", "예 (레트로)", "是（复古）", "是（復古）");
        p("↳ Filtro CRT (base)", "↳ CRT filter (base)", "↳ Filtre CRT (base)", "↳ CRT-Filter (Basis)", "↳ Filtro CRT (base)", "↳ Filtro CRT (base)", "↳ CRTフィルター (標準)", "↳ CRT 필터 (기본)", "↳ CRT 滤镜（原版）", "↳ CRT 濾鏡（原版）");
        p("↳ Dithering PSX (base)", "↳ PSX dithering (base)", "↳ Dithering PSX (base)", "↳ PSX-Dithering (Basis)", "↳ Dithering PSX (base)", "↳ Dithering PSX (base)", "↳ PSXディザ (標準)", "↳ PSX 디더링 (기본)", "↳ PSX 抖动（原版）", "↳ PSX 抖動（原版）");
        p("⚠ El filtro original y sus 2 subfiltros solo actúan en modo Retro y son incompatibles con nuestro filtro visual y FSR/FXAA/CAS.",
                "⚠ The original filter and its 2 sub-filters only apply in Retro mode and cannot be combined with visual filters or FSR/FXAA/CAS.",
                "⚠ Le filtre original et ses 2 sous-filtres n'agissent qu'en mode Rétro et sont incompatibles avec nos filtres et FSR/FXAA/CAS.",
                "⚠ Der Originalfilter und seine 2 Unterfilter wirken nur im Retro-Modus und sind nicht mit Bildfiltern oder FSR/FXAA/CAS kombinierbar.",
                "⚠ O filtro original e seus 2 subfiltros só atuam no modo Retro e são incompatíveis com filtros visuais e FSR/FXAA/CAS.",
                "⚠ Il filtro originale e i suoi 2 sottofiltri agiscono solo in modalità Retro e sono incompatibili con filtri visivi e FSR/FXAA/CAS.",
                "⚠ 標準フィルターと2つの子項目はレトロモード時のみ有効で、映像フィルターやFSR/FXAA/CASとは併用できません。",
                "⚠ 원본 필터와 2개의 하위 필터는 레트로 모드에서만 작동하며, 시각 필터 및 FSR/FXAA/CAS와 함께 사용할 수 없습니다.",
                "⚠ 原版滤镜及其两个子项仅在复古模式下生效，且无法与视觉滤镜或 FSR/FXAA/CAS 同时启用。",
                "⚠ 原版濾鏡及其兩個子項僅在復古模式下生效，且無法與視覺濾鏡或 FSR/FXAA/CAS 同時啟用。");
        p("⚠ Los 2 subfiltros dependen del filtro original; incompatible con filtro visual y FSR/FXAA/CAS.",
                "⚠ Sub-filters require original filter; incompatible with visual filters and FSR/FXAA/CAS.",
                "⚠ Les 2 sous-filtres dépendent du filtre original ; incompatible avec filtres et FSR/FXAA/CAS.",
                "⚠ Unterfilter benötigen den Originalfilter; nicht kombinierbar mit Bildfiltern/FSR/FXAA/CAS.",
                "⚠ Os 2 subfiltros dependem do filtro original; incompatível com filtros e FSR/FXAA/CAS.",
                "⚠ I 2 sottofiltri richiedono il filtro originale; incompatibile con filtri e FSR/FXAA/CAS.",
                "⚠ 2つの子項目は標準フィルター必須。映像フィルター/FSR/FXAA/CASと併用不可。",
                "⚠ 2개의 하위 필터는 원본 필터가 필요하며, 시각 필터 및 FSR/FXAA/CAS와 호환되지 않습니다.",
                "⚠ 两个子项依赖原版滤镜，与视觉滤镜和 FSR/FXAA/CAS 不兼容。",
                "⚠ 兩個子項依賴原版濾鏡，與視覺濾鏡和 FSR/FXAA/CAS 不相容。");
        p("Filtro visual", "Visual filter", "Filtre visuel", "Bildfilter", "Filtro visual", "Filtro visivo", "映像フィルター", "시각 필터", "视觉滤镜", "視覺濾鏡");
        p("PSX Retro (Dither)", "PSX Retro (Dither)", "PSX Rétro (Dither)", "PSX Retro (Dither)", "PSX Retro (Dither)", "PSX Retro (Dither)", "PSX レトロ (ディザ)", "PSX 레트로 (디더)", "PSX 复古 (抖动)", "PSX 復古 (抖動)");
        p("PSX Retro", "PSX Retro", "PSX Rétro", "PSX Retro", "PSX Retro", "PSX Retro", "PSX レトロ", "PSX 레트로", "PSX 复古", "PSX 復古");
        p("VHS Terror 1990", "VHS Horror 1990", "VHS Horreur 1990", "VHS Horror 1990", "VHS Terror 1990", "VHS Horror 1990", "VHS ホラー 1990", "VHS 호러 1990", "VHS 恐怖 1990", "VHS 恐怖 1990");
        p("Cine Survival", "Survival Cinema", "Cinéma Survival", "Survival-Kino", "Cinema Survival", "Cinema Survival", "サバイバルシネマ", "서바이벌 시네마", "生存电影", "生存電影");
        p("Noir (B/N)", "Noir (B&W)", "Noir (N&B)", "Noir (S/W)", "Noir (P&B)", "Noir (B/N)", "ノワール (モノクロ)", "누아르 (흑백)", "黑色电影 (黑白)", "黑色電影 (黑白)");
        p("Visión Nocturna", "Night Vision", "Vision nocturne", "Nachtsicht", "Visão noturna", "Visione notturna", "ナイトビジョン", "야간 투시", "夜视仪", "夜視儀");
        p("Colores Vivos", "Vivid Colors", "Couleurs vives", "Kräftige Farben", "Cores vivas", "Colori vividi", "ビビッドカラー", "선명한 색상", "鲜艳色彩", "鮮豔色彩");
        p("Líneas de escaneo", "Scanlines", "Lignes de balayage", "Scanlines", "Linhas de varredura", "Scanlines", "スキャンライン", "스캔라인", "扫描线", "掃描線");
        p("Antialiasing / Reescalado", "Anti-aliasing / Upscaling", "Anticrénelage / Upscale", "Kantenglättung / Upscale", "Antialiasing / Escala", "Antialiasing / Upscale", "アンチエイリアス / 超解像", "안티앨리어싱 / 업스케일", "抗锯齿 / 超分辨率", "抗鋸齒 / 超解析度");
        p("Antialiasing / FSR", "Anti-aliasing / FSR", "Anticrénelage / FSR", "AA / FSR", "AA / FSR", "AA / FSR", "AA / FSR", "AA / FSR", "抗锯齿 / FSR", "抗鋸齒 / FSR");
        p("AMD CAS (Nitidez)", "AMD CAS (Sharpen)", "AMD CAS (Netteté)", "AMD CAS (Schärfe)", "AMD CAS (Nitidez)", "AMD CAS (Nitidezza)", "AMD CAS (シャープ)", "AMD CAS (선명도)", "AMD CAS (锐化)", "AMD CAS (銳化)");
        p("Nitidez FSR / CAS", "FSR / CAS sharpness", "Netteté FSR / CAS", "FSR-/CAS-Schärfe", "Nitidez FSR / CAS", "Nitidezza FSR / CAS", "FSR / CAS シャープネス", "FSR / CAS 선명도", "FSR / CAS 锐度", "FSR / CAS 銳度");
        p("Suave", "Soft", "Douce", "Weich", "Suave", "Leggera", "弱", "약하게", "柔和", "柔和");
        p("Media", "Medium", "Moyenne", "Mittel", "Média", "Media", "中", "보통", "中", "中");
        p("Alta", "High", "Élevée", "Hoch", "Alta", "Alta", "強", "높음", "高", "高");
        p("Máxima", "Max", "Max", "Max", "Máxima", "Massima", "最大", "최대", "最高", "最高");
        p("Escala de resolución", "Resolution scale", "Échelle de résolution", "Auflösungsskala", "Escala de resolução", "Scala risoluzione", "解像度スケール", "해상도 스케일", "分辨率缩放", "解析度縮放");
        p("0.5x (Rápido)", "0.5x (Fast)", "0.5x (Rapide)", "0.5x (Schnell)", "0.5x (Rápido)", "0.5x (Veloce)", "0.5x (高速)", "0.5x (빠름)", "0.5x (流畅)", "0.5x (流暢)");
        p("0.75x (Equilibrado)", "0.75x (Balanced)", "0.75x (Équilibré)", "0.75x (Ausgeglichen)", "0.75x (Equilibrado)", "0.75x (Bilanciato)", "0.75x (バランス)", "0.75x (균형)", "0.75x (均衡)", "0.75x (均衡)");
        p("1.0x (Nativa)", "1.0x (Native)", "1.0x (Native)", "1.0x (Nativ)", "1.0x (Nativa)", "1.0x (Nativa)", "1.0x (標準)", "1.0x (기본)", "1.0x (原生)", "1.0x (原生)");
        p("1.25x (Nítido)", "1.25x (Sharp)", "1.25x (Net)", "1.25x (Scharf)", "1.25x (Nítido)", "1.25x (Nitido)", "1.25x (クッキリ)", "1.25x (선명)", "1.25x (清晰)", "1.25x (清晰)");
        p("1.5x (Ultra)", "1.5x (Ultra)", "1.5x (Ultra)", "1.5x (Ultra)", "1.5x (Ultra)", "1.5x (Ultra)", "1.5x (最高)", "1.5x (울트라)", "1.5x (极致)", "1.5x (極致)");
        p("Relación de aspecto", "Aspect ratio", "Format d'image", "Seitenverhältnis", "Proporção", "Proporzioni", "アスペクト比", "화면 비율", "画面比例", "畫面比例");
        p("Auto (16:9 / 4:3)", "Auto (16:9 / 4:3)", "Auto (16:9 / 4:3)", "Auto (16:9 / 4:3)", "Auto (16:9 / 4:3)", "Auto (16:9 / 4:3)", "自動 (16:9 / 4:3)", "자동 (16:9 / 4:3)", "自动 (16:9 / 4:3)", "自動 (16:9 / 4:3)");
        p("Forzar 16:9", "Force 16:9", "Forcer 16:9", "16:9 erzwingen", "Forçar 16:9", "Forza 16:9", "16:9 固定", "16:9 고정", "强制 16:9", "強制 16:9");
        p("Forzar 4:3", "Force 4:3", "Forcer 4:3", "4:3 erzwingen", "Forçar 4:3", "Forza 4:3", "4:3 固定", "4:3 고정", "强制 4:3", "強制 4:3");
        p("Frecuencia objetivo", "Target frame rate", "IPS cible", "Ziel-Bildrate", "Taxa de quadros", "FPS obiettivo", "目標フレームレート", "목표 프레임", "目标帧率", "目標幀率");
        p("ℹ Este subfiltro solo actúa con «Filtro original del juego» activado.",
                "ℹ This sub-filter only works when 'Original game filter' is enabled.",
                "ℹ Ce sous-filtre n'agit que lorsque le filtre original est activé.",
                "ℹ Dieser Unterfilter wirkt nur bei aktiviertem Originalfilter.",
                "ℹ Este subfiltro só funciona com o filtro original ativado.",
                "ℹ Questo sottofiltro agisce solo con il filtro originale attivo.",
                "ℹ この項目は「ゲーム標準フィルター」有効時のみ動作します。",
                "ℹ 이 하위 필터는 '원본 게임 필터'가 켜져 있을 때만 작동합니다.",
                "ℹ 此子项仅在开启「游戏原版滤镜」时生效。",
                "ℹ 此子項僅在開啟「遊戲原版濾鏡」時生效。");
        p("ℹ Solo actúa con «Filtro original del juego» activado.",
                "ℹ Only works with 'Original game filter' enabled.",
                "ℹ Actif uniquement avec le filtre original.",
                "ℹ Nur mit Originalfilter aktiv.",
                "ℹ Só atua com o filtro original ativado.",
                "ℹ Solo con filtro originale attivo.",
                "ℹ 標準フィルター有効時のみ動作します。",
                "ℹ 원본 필터 활성화 시에만 작동합니다.",
                "ℹ 仅在开启原版滤镜时生效。",
                "ℹ 僅在開啟原版濾鏡時生效。");
        p("⚠ Se ha desactivado «Filtro original del juego».\nNo se pueden tener activos a la vez con las mejoras de nitidez.",
                "⚠ 'Original game filter' was turned off.\nCannot be combined with sharpness upgrades.",
                "⚠ Filtre original désactivé.\nIncompatible avec les améliorations de netteté.",
                "⚠ Originalfilter wurde deaktiviert.\nNicht kombinierbar mit Schärfeverbesserungen.",
                "⚠ Filtro original desativado.\nIncompatível com melhorias de nitidez.",
                "⚠ Filtro originale disattivato.\nIncompatibile con miglioramenti nitidezza.",
                "⚠ 標準フィルターをオフにしました。\n超解像/シャープネスとは併用できません。",
                "⚠ 원본 필터가 꺼졌습니다.\n선명도 향상과 함께 사용할 수 없습니다.",
                "⚠ 已关闭「游戏原版滤镜」。\n无法与锐化增强同时使用。",
                "⚠ 已關閉「遊戲原版濾鏡」。\n無法與銳化增強同時使用。");
        p("⚠ Se ha desactivado «Filtro original del juego».\nNo se pueden tener activos a la vez con los filtros visuales.",
                "⚠ 'Original game filter' was turned off.\nCannot be combined with visual filters.",
                "⚠ Filtre original désactivé.\nIncompatible avec les filtres visuels.",
                "⚠ Originalfilter wurde deaktiviert.\nNicht kombinierbar mit Bildfiltern.",
                "⚠ Filtro original desativado.\nIncompatível com filtros visuais.",
                "⚠ Filtro originale disattivato.\nIncompatibile con i filtri visivi.",
                "⚠ 標準フィルターをオフにしました。\n映像フィルターとは併用できません。",
                "⚠ 원본 필터가 꺼졌습니다.\n시각 필터와 함께 사용할 수 없습니다.",
                "⚠ 已关闭「游戏原版滤镜」。\n无法与视觉滤镜同时使用。",
                "⚠ 已關閉「遊戲原版濾鏡」。\n無法與視覺濾鏡同時使用。");
        p("⚠ Se ha desactivado la mejora de nitidez / filtro visual.\nNo se pueden usar a la vez con el filtro original del juego.",
                "⚠ Sharpness upgrade / visual filter was turned off.\nCannot be combined with the original game filter.",
                "⚠ Netteté / filtre visuel désactivé.\nIncompatible avec le filtre original.",
                "⚠ Schärfe / Bildfilter wurde deaktiviert.\nNicht kombinierbar mit dem Originalfilter.",
                "⚠ Nitidez / filtro visual desativado.\nIncompatível com o filtro original.",
                "⚠ Nitidezza / filtro visivo disattivato.\nIncompatibile con il filtro originale.",
                "⚠ シャープネス/映像フィルターをオフにしました。\n標準フィルターとは併用できません。",
                "⚠ 선명도 향상 / 시각 필터가 꺼졌습니다.\n원본 필터와 함께 사용할 수 없습니다.",
                "⚠ 已关闭锐化增强 / 视觉滤镜。\n无法与原版滤镜同时使用。",
                "⚠ 已關閉銳化增強 / 視覺濾鏡。\n無法與原版濾鏡同時使用。");
        p("⚠ Se ha desactivado «Filtro original del juego».\nNo se pueden usar a la vez con mejoras de nitidez.",
                "⚠ 'Original game filter' was turned off.\nCannot be combined with sharpness upgrades.",
                "⚠ Filtre original désactivé.\nIncompatible avec la netteté.",
                "⚠ Originalfilter deaktiviert.\nNicht kombinierbar mit Schärfe.",
                "⚠ Filtro original desativado.\nIncompatível com nitidez.",
                "⚠ Filtro originale disattivato.\nIncompatibile con nitidezza.",
                "⚠ 標準フィルターをオフにしました。\nシャープネスとは併用できません。",
                "⚠ 원본 필터가 꺼졌습니다.\n선명도 향상과 함께 사용할 수 없습니다.",
                "⚠ 已关闭「游戏原版滤镜」。\n无法与锐化增强同时使用。",
                "⚠ 已關閉「遊戲原版濾鏡」。\n無法與銳化增強同時使用。");
        p("⚠ Se ha desactivado «Filtro original del juego».\nNo se pueden usar a la vez con filtros visuales.",
                "⚠ 'Original game filter' was turned off.\nCannot be combined with visual filters.",
                "⚠ Filtre original désactivé.\nIncompatible avec les filtres visuels.",
                "⚠ Originalfilter deaktiviert.\nNicht kombinierbar mit Bildfiltern.",
                "⚠ Filtro original desativado.\nIncompatível com filtros visuais.",
                "⚠ Filtro originale disattivato.\nIncompatibile con filtri visivi.",
                "⚠ 標準フィルターをオフにしました。\n映像フィルターとは併用できません。",
                "⚠ 원본 필터가 꺼졌습니다.\n시각 필터와 함께 사용할 수 없습니다.",
                "⚠ 已关闭「游戏原版滤镜」。\n无法与视觉滤镜同时使用。",
                "⚠ 已關閉「遊戲原版濾鏡」。\n無法與視覺濾鏡同時使用。");
        p("⚠ Se ha desactivado la mejora de nitidez / filtro visual.\nNo se pueden usar a la vez con el filtro original.",
                "⚠ Sharpness / visual filter was turned off.\nCannot be combined with original filter.",
                "⚠ Netteté / filtre visuel désactivé.\nIncompatible avec le filtre original.",
                "⚠ Schärfe / Bildfilter deaktiviert.\nNicht kombinierbar mit Originalfilter.",
                "⚠ Nitidez / filtro visual desativado.\nIncompatível com filtro original.",
                "⚠ Nitidezza / filtro visivo disattivato.\nIncompatibile con filtro originale.",
                "⚠ シャープネス/映像フィルターをオフにしました。\n標準フィルターとは併用できません。",
                "⚠ 선명도 / 시각 필터가 꺼졌습니다.\n원본 필터와 함께 사용할 수 없습니다.",
                "⚠ 已关闭锐化 / 视觉滤镜。\n无法与原版滤镜同时使用。",
                "⚠ 已關閉銳化 / 視覺濾鏡。\n無法與原版濾鏡同時使用。");

        // Controles
        p("Controles táctiles", "Touch controls", "Contrôles tactiles", "Touch-Steuerung", "Controles táteis", "Controlli touch", "タッチ操作", "터치 컨트롤", "触控按键", "觸控按鍵");
        p("Automático (mando/táctil)", "Auto (pad/touch)", "Auto (manette/tactile)", "Auto (Pad/Touch)", "Auto (controle/toque)", "Auto (pad/touch)", "自動 (パッド/タッチ)", "자동 (패드/터치)", "自动 (手柄/触控)", "自動 (手把/觸控)");
        p("Siempre visibles", "Always shown", "Toujours visibles", "Immer sichtbar", "Sempre visíveis", "Sempre visibili", "常に表示", "항상 표시", "始终显示", "始終顯示");
        p("Siempre", "Always", "Toujours", "Immer", "Sempre", "Sempre", "常に", "항상", "始终", "始終");
        p("✋  Editar posición de controles táctiles",
                "✋  Edit touch control layout",
                "✋  Déplacer les boutons tactiles",
                "✋  Touch-Layout bearbeiten",
                "✋  Editar posição dos controles",
                "✋  Modifica layout touch",
                "✋  タッチ配置を編集",
                "✋  터치 버튼 위치 편집",
                "✋  编辑触控按键位置",
                "✋  編輯觸控按鍵位置");
        p("Disposición de botones", "Button layout", "Disposition boutons", "Tastenlayout", "Layout dos botões", "Layout pulsanti", "ボタン配置", "버튼 배열", "按键布局", "按鍵布局");
        p("Auto (dispositivo)", "Auto (device)", "Auto (appareil)", "Auto (Gerät)", "Auto (dispositivo)", "Auto (dispositivo)", "自動 (端末)", "자동 (기기)", "自动 (设备)", "自動 (裝置)");
        p("Vibración", "Vibration", "Vibration", "Vibration", "Vibração", "Vibrazione", "振動", "진동", "震动", "震動");
        p("Sí (mandos y consola)", "Yes (pad & device)", "Oui (manette et console)", "Ja (Pad & Gerät)", "Sim (controle e console)", "Sì (pad e console)", "はい (パッド/本体)", "예 (패드 및 기기)", "是 (手柄和机身)", "是 (手把與機身)");
        p("📳  Probar vibración", "📳  Test vibration", "📳  Tester vibration", "📳  Vibration testen", "📳  Testar vibração", "📳  Testa vibrazione", "📳  振動テスト", "📳  진동 테스트", "📳  测试震动", "📳  測試震動");
        p("Mando físico:", "Gamepad:", "Manette :", "Gamepad:", "Controle:", "Gamepad:", "ゲームパッド:", "게임패드:", "实体手柄：", "實體手把：");
        p("Detectado", "Detected", "Détectée", "Erkannt", "Detectado", "Rilevato", "検出済み", "감지됨", "已检测", "已偵測");
        p("No detectado (táctil automático)", "Not detected (auto touch)", "Non détectée (tactile auto)", "Nicht erkannt (Auto-Touch)", "Não detectado (toque auto)", "Non rilevato (touch auto)", "未検出 (自動タッチ)", "미감지 (자동 터치)", "未检测到（自动触控）", "未偵測到（自動觸控）");

        // Trucos
        p("Salud infinita (Modo Dios)", "Infinite health (God Mode)", "Vie infinie (Mode Dieu)", "Unendl. Gesundheit (Gott)", "Vida infinita (Modo Deus)", "Salute infinita (God Mode)", "体力無限 (無敵)", "무한 체력 (갓 모드)", "无限生命 (无敌模式)", "無限生命 (無敵模式)");
        p("Munición infinita", "Infinite ammo", "Munitions infinies", "Unendl. Munition", "Munição infinita", "Munizioni infinite", "弾薬無限", "무한 탄약", "无限弹药", "無限彈藥");
        p("Reloj congelado (Rango S)", "Freeze timer (S Rank)", "Chrono figé (Rang S)", "Timer einfrieren (S-Rang)", "Tempo congelado (Rank S)", "Timer bloccato (Rango S)", "タイマー停止 (Sランク)", "타이머 정지 (S랭크)", "冻结计时 (S评价)", "凍結計時 (S評價)");
        p("Linterna potente (Sin oscuridad)", "Bright flashlight (No dark)", "Lampe puissante (Clair)", "Helle Taschenlampe", "Lanterna forte (Sem escuro)", "Torcia potente", "強力ライト (明所)", "강력 손전등", "强光手电 (去暗)", "強光手電 (去暗)");
        p("Linterna potente", "Bright flashlight", "Lampe puissante", "Helle Taschenlampe", "Lanterna forte", "Torcia potente", "強力ライト", "강력 손전등", "强光手电", "強光手電");
        p("Desbloquear extras (Steam)", "Unlock extras", "Débloquer les bonus", "Extras freischalten", "Desbloquear extras", "Sblocca extra", "エクストラ解放", "엑스트라 잠금 해제", "解锁额外内容", "解鎖額外內容");
        p("Velocidad del juego", "Game speed", "Vitesse du jeu", "Spielgeschwindigkeit", "Velocidade do jogo", "Velocità di gioco", "ゲーム速度", "게임 속도", "游戏速度", "遊戲速度");
        p("0.5x (Lento)", "0.5x (Slow)", "0.5x (Lent)", "0.5x (Langsam)", "0.5x (Lento)", "0.5x (Lento)", "0.5x (スロー)", "0.5x (느림)", "0.5x (慢速)", "0.5x (慢速)");
        p("1x (Normal)", "1x (Normal)", "1x (Normal)", "1x (Normal)", "1x (Normal)", "1x (Normale)", "1x (標準)", "1x (보통)", "1x (正常)", "1x (正常)");
        p("2x (Turbo)", "2x (Turbo)", "2x (Turbo)", "2x (Turbo)", "2x (Turbo)", "2x (Turbo)", "2x (ターボ)", "2x (터보)", "2x (加速)", "2x (加速)");

        // Créditos
        p("Juego original desarrollado por SFB Games (Adam Vian & Tom Vian)\nMúsica original de Ockeroid",
                "Original game by SFB Games (Adam Vian & Tom Vian)\nOriginal music by Ockeroid",
                "Jeu original par SFB Games (Adam Vian & Tom Vian)\nMusique originale par Ockeroid",
                "Originalspiel von SFB Games (Adam Vian & Tom Vian)\nOriginalmusik von Ockeroid",
                "Jogo original por SFB Games (Adam Vian & Tom Vian)\nMúsica original de Ockeroid",
                "Gioco originale di SFB Games (Adam Vian & Tom Vian)\nMusica originale di Ockeroid",
                "原作: SFB Games (Adam Vian & Tom Vian)\n音楽: Ockeroid",
                "원작: SFB Games (Adam Vian & Tom Vian)\n음악: Ockeroid",
                "原作：SFB Games (Adam Vian & Tom Vian)\n音乐：Ockeroid",
                "原作：SFB Games (Adam Vian & Tom Vian)\n音樂：Ockeroid");
        p("Agradecimientos especiales a @Juanmote por su manuscrito de porteo en Unity",
                "Special thanks to @Juanmote for his Unity porting manuscript",
                "Remerciements spéciaux à @Juanmote pour son manuscrit de portage Unity",
                "Besonderer Dank an @Juanmote für sein Unity-Portierungsmanuskript",
                "Agradecimentos especiais a @Juanmote pelo seu manuscrito de port para Unity",
                "Ringraziamenti speciali a @Juanmote per il suo manoscritto di porting Unity",
                "Unity移植マニュアルを提供してくれた @Juanmote に特別な感謝を",
                "Unity 포팅 매뉴얼을 공유해 준 @Juanmote 님께 특별한 감사를 드립니다",
                "特别感谢 @Juanmote 提供的 Unity 移植技术手册",
                "特別感謝 @Juanmote 提供的 Unity 移植技術手冊");
        p("Proyecto fan, no oficial.\nTodos los créditos y derechos pertenecen a sus respectivos autores.\nEsta versión no incluye material con copyright; requiere tu copia legal de PC.",
                "Unofficial fan port.\nAll rights belong to their respective owners.\nNo copyrighted game data is included; requires your legal PC copy.",
                "Portage fan non officiel.\nTous droits réservés à leurs auteurs respectifs.\nAucun contenu protégé inclus ; nécessite votre copie PC légale.",
                "Inoffizieller Fan-Port.\nAlle Rechte liegen bei den jeweiligen Inhabern.\nKeine urheberrechtlich geschützten Daten enthalten; PC-Kopie erforderlich.",
                "Port de fã não oficial.\nTodos os direitos pertencem aos seus respectivos autores.\nNenhum material com copyright incluído; requer sua cópia legal de PC.",
                "Port fan non ufficiale.\nTutti i diritti appartengono ai rispettivi autori.\nNessun file protetto incluso; richiede la tua copia PC legale.",
                "非公式ファン移植プロジェクト。\n権利は各著作者に帰属します。\n著作権データは含まれておらず、正規PC版が必要です。",
                "비공식 팬 포트입니다.\n모든 권리는 각 원저작자에게 있습니다.\n저작권 데이터는 포함되지 않으며 정품 PC판이 필요합니다.",
                "非官方粉丝移植项目。\n所有权利归原作者所有。\n不包含受版权保护的文件，需使用正版 PC 游戏数据。",
                "非官方粉絲移植專案。\n所有權利歸原作者所有。\n不包含受版權保護的檔案，需使用正版 PC 遊戲資料。");

        // Menú rápido en juego
        p("▶  Reanudar partida", "▶  Resume game", "▶  Reprendre", "▶  Fortsetzen", "▶  Continuar", "▶  Riprendi", "▶  ゲーム再開", "▶  게임 재개", "▶  继续游戏", "▶  繼續遊戲");
        p("💾  Guardar partida", "💾  Save game", "💾  Sauvegarder", "💾  Speichern", "💾  Salvar jogo", "💾  Salva partita", "💾  セーブ", "💾  저장하기", "💾  保存进度", "💾  儲存進度");
        p("📂  Cargar partida", "📂  Load game", "📂  Charger", "📂  Laden", "📂  Carregar jogo", "📂  Carica partita", "📂  ロード", "📂  불러오기", "📂  读取进度", "📂  讀取進度");
        p("⌂  Volver al Launcher", "⌂  Back to Launcher", "⌂  Retour au lanceur", "⌂  Zum Launcher", "⌂  Voltar ao Launcher", "⌂  Torna al Launcher", "⌂  ランチャーへ戻る", "⌂  런처로 돌아가기", "⌂  返回启动器", "⌂  返回啟動器");
        p("✕  Salir del juego", "✕  Quit game", "✕  Quitter le jeu", "✕  Spiel beenden", "✕  Sair do jogo", "✕  Esci dal gioco", "✕  ゲーム終了", "✕  게임 종료", "✕  退出游戏", "✕  退出遊戲");
        p("Elige una ranura para guardar tu posición y progreso:",
                "Choose a slot to save your position and progress:",
                "Choisissez un emplacement pour sauvegarder :",
                "Wähle einen Slot zum Speichern:",
                "Escolha um slot para salvar:",
                "Scegli uno slot per salvare:",
                "セーブするスロットを選択:",
                "저장할 슬롯을 선택하세요:",
                "选择保存槽位：",
                "選擇儲存槽位：");
        p("Elige una ranura para cargar:",
                "Choose a slot to load:",
                "Choisissez un emplacement à charger :",
                "Wähle einen Slot zum Laden:",
                "Escolha um slot para carregar:",
                "Scegli uno slot da caricare:",
                "ロードするスロットを選択:",
                "불러올 슬롯을 선택하세요:",
                "选择读取槽位：",
                "選擇讀取槽位：");
        p("Esta ranura está vacía.",
                "This slot is empty.",
                "Cet emplacement est vide.",
                "Dieser Slot ist leer.",
                "Este slot está vazio.",
                "Questo slot è vuoto.",
                "このスロットは空です。",
                "이 슬롯은 비어 있습니다.",
                "此槽位为空。",
                "此槽位為空。");

        // Backup
        p("Hacer copia (.zip)", "Create backup (.zip)", "Créer backup (.zip)", "Backup erstellen (.zip)", "Criar backup (.zip)", "Crea backup (.zip)", "バックアップ作成 (.zip)", "백업 만들기 (.zip)", "创建备份 (.zip)", "建立備份 (.zip)");
        p("Restaurar una copia", "Restore backup", "Restaurer une copie", "Backup wiederherstellen", "Restaurar backup", "Ripristina backup", "バックアップ復元", "백업 복원", "恢复备份", "還原備份");
        p("Todavía no hay partidas guardadas.", "No saved games yet.", "Aucune sauvegarde pour l'instant.", "Noch keine Spielstände.", "Ainda não há saves.", "Nessun salvataggio.", "まだセーブがありません。", "저장된 파일이 없습니다.", "暂无存档。", "尚無存檔。");
        p("Copia guardada", "Backup saved", "Sauvegarde créée", "Backup gespeichert", "Backup salvo", "Backup salvato", "バックアップ保存完了", "백업 저장됨", "备份已保存", "備份已儲存");
        p("Restaurar copia", "Restore backup", "Restaurer", "Wiederherstellen", "Restaurar backup", "Ripristina backup", "復元", "복원", "恢复备份", "還原備份");
        p("Se sustituyen las partidas actuales por las de la copia.",
                "Current saves will be replaced by the backup.",
                "Les sauvegardes actuelles seront remplacées.",
                "Aktuelle Spielstände werden überschrieben.",
                "Os saves atuais serão substituídos pelos do backup.",
                "I salvataggi attuali verranno sostituiti.",
                "現在のセーブをバックアップで上書きします。",
                "현재 세이브를 백업 파일로 교체합니다。",
                "当前存档将被备份文件替换。",
                "目前存檔將被備份檔案取代。");
        p("Restaurar", "Restore", "Restaurer", "Wiederherstellen", "Restaurar", "Ripristina", "復元", "복원", "恢复", "還原");

        // Logros
        p("DESBLOQUEADO", "UNLOCKED", "DÉBLOQUÉ", "FREIGESCHALTET", "DESBLOQUEADO", "SBLOCCATO", "解除済み", "달성", "已解锁", "已解鎖");
        p("BLOQUEADO", "LOCKED", "VERROUILLÉ", "GESPERRT", "BLOQUEADO", "BLOCCATO", "未解除", "잠김", "未解锁", "未解鎖");
        p("Logro oculto. Sigue explorando Crow Country.",
                "Hidden achievement. Keep exploring Crow Country.",
                "Succès caché. Continuez d'explorer Crow Country.",
                "Versteckter Erfolg. Erkunde Crow Country weiter.",
                "Conquista oculta. Continue explorando Crow Country.",
                "Obiettivo nascosto. Continua a esplorare Crow Country.",
                "隠し実績。探索を続けましょう。",
                "숨겨진 업적. 계속 탐험하세요.",
                "隐藏成就，继续探索 Crow Country。",
                "隱藏成就，繼續探索 Crow Country。");
        p("▲ / ▼ desplazarse  ·  Ⓑ volver",
                "▲ / ▼ scroll  ·  Ⓑ back",
                "▲ / ▼ défiler  ·  Ⓑ retour",
                "▲ / ▼ scrollen  ·  Ⓑ zurück",
                "▲ / ▼ rolar  ·  Ⓑ voltar",
                "▲ / ▼ scorri  ·  Ⓑ indietro",
                "▲ / ▼ スクロール  ·  Ⓑ 戻る",
                "▲ / ▼ 스크롤  ·  Ⓑ 뒤로",
                "▲ / ▼ 滚动  ·  Ⓑ 返回",
                "▲ / ▼ 捲動  ·  Ⓑ 返回");

        // Editor táctil
        p("Posición de controles guardada",
                "Touch layout saved",
                "Disposition enregistrée",
                "Layout gespeichert",
                "Posição dos controles salva",
                "Posizione salvata",
                "配置を保存しました",
                "버튼 위치 저장됨",
                "按键位置已保存",
                "按鍵位置已儲存");
        p("Arrastra cada botón a tu gusto  ·  Se guarda para modo ",
                "Drag each button where you like  ·  Saved for ",
                "Déplacez chaque bouton  ·  Enregistré pour ",
                "Tasten frei verschieben  ·  Gespeichert für ",
                "Arraste cada botão  ·  Salvo para modo ",
                "Trascina ogni pulsante  ·  Salvato per ",
                "ボタンをドラッグして配置  ·  保存モード: ",
                "버튼을 원하는 위치로 드래그  ·  저장 모드: ",
                "拖动按钮调整位置  ·  保存为 ",
                "拖動按鍵調整位置  ·  儲存為 ");
        p("Estilo de controles táctiles",
                "Touch button style",
                "Style des boutons tactiles",
                "Touch-Tastenstil",
                "Estilo dos botões táteis",
                "Stile pulsanti touch",
                "タッチボタンのデザイン",
                "터치 버튼 스타일",
                "触控按键样式",
                "觸控按鍵樣式");
        p("Crow Country", "Crow Country", "Crow Country", "Crow Country", "Crow Country", "Crow Country", "Crow Country", "Crow Country", "Crow Country", "Crow Country");
        p("Estilo: Crow", "Style: Crow", "Style : Crow", "Stil: Crow", "Estilo: Crow", "Stile: Crow", "外観: Crow", "스타일: Crow", "样式: Crow", "樣式: Crow");
        p("Estilo: Xbox", "Style: Xbox", "Style : Xbox", "Stil: Xbox", "Estilo: Xbox", "Stile: Xbox", "外観: Xbox", "스타일: Xbox", "样式: Xbox", "樣式: Xbox");
        p("Reasignar botón", "Reassign button", "Réassigner le bouton", "Taste neu belegen", "Reatribuir botão", "Riassegna pulsante", "ボタン割り当て変更", "버튼 재지정", "重新映射按键", "重新映射按鍵");
        p("Usar / Interactuar", "Use / Interact", "Utiliser / Interagir", "Benutzen / Interagieren", "Usar / Interagir", "Usa / Interagisci", "調べる / 使う", "사용 / 상호작용", "使用 / 交互", "使用 / 互動");
        p("Correr / Cancelar", "Run / Cancel", "Courir / Annuler", "Rennen / Abbrechen", "Correr / Cancelar", "Corri / Annulla", "走る / キャンセル", "달리기 / 취소", "奔跑 / 取消", "奔跑 / 取消");
        p("Apuntar", "Aim", "Viser", "Zielen", "Mirar", "Mira", "構える", "조준", "瞄准", "瞄準");
        p("Disparar", "Shoot", "Tirer", "Schießen", "Atirar", "Spara", "撃つ", "발사", "射击", "射擊");
        p("Recargar", "Reload", "Recharger", "Nachladen", "Recarregar", "Ricarica", "リロード", "재장전", "装弹", "裝彈");
        p("Linterna", "Flashlight", "Lampe torche", "Taschenlampe", "Lanterna", "Torcia", "ライト", "손전등", "手电筒", "手電筒");
        p("Mapa", "Map", "Carte", "Karte", "Mapa", "Mappa", "マップ", "지도", "地图", "地圖");
        p("Inventario", "Inventory", "Inventaire", "Inventar", "Inventário", "Inventario", "アイテム", "인벤토리", "物品栏", "物品欄");
        p("Pausa", "Pause", "Pause", "Pause", "Pausa", "Pausa", "ポーズ", "일시정지", "暂停", "暫停");
        p("Arrastra para mover · Toca un botón para reasignar · ",
                "Drag to move · Tap a button to remap · ",
                "Glissez pour déplacer · Touchez pour réassigner · ",
                "Ziehen zum Verschieben · Tippen zum Belegen · ",
                "Arraste para mover · Toque para reatribuir · ",
                "Trascina per spostare · Tocca per riassegnare · ",
                "ドラッグで移動 · タップで割当変更 · ",
                "드래그하여 이동 · 탭하여 재지정 · ",
                "拖动移动 · 点击按键重新映射 · ",
                "拖動移動 · 點擊按鍵重新映射 · ");
        p("Controles táctiles guardados",
                "Touch controls saved",
                "Contrôles tactiles enregistrés",
                "Touch-Steuerung gespeichert",
                "Controles táteis salvos",
                "Controlli touch salvati",
                "タッチ操作を保存しました",
                "터치 컨트롤 저장됨",
                "触控按键已保存",
                "觸控按鍵已儲存");
        p("Intercambiado:", "Swapped:", "Échangé :", "Getauscht:", "Trocado:", "Scambiato:", "入れ替え:", "교체됨:", "已交换:", "已交換:");
        p("Botiquín / Y", "Medkit / Y", "Soin / Y", "Heilung / Y", "Kit médico / Y", "Cura / Y", "回復 / Y", "회복 / Y", "急救 / Y", "急救 / Y");
        p("Botón RB", "RB button", "Bouton RB", "RB-Taste", "Botão RB", "Pulsante RB", "RB ボタン", "RB 버튼", "RB 键", "RB 鍵");
        p("Gatillo LT (Apuntar)", "LT trigger (Aim)", "Gâchette LT (Viser)", "LT-Trigger (Zielen)", "Gatilho LT (Mirar)", "Grilletto LT (Mira)", "LT トリガー (構え)", "LT 트리거 (조준)", "LT 扳机 (瞄准)", "LT 扳機 (瞄準)");
        p("Gatillo RT (Disparo/Recarga)", "RT trigger (Shoot/Reload)", "Gâchette RT (Tir/Rech.)", "RT-Trigger (Schuss/Nachl.)", "Gatilho RT (Atirar/Rec.)", "Grilletto RT (Spara/Ric.)", "RT トリガー (射撃/リロード)", "RT 트리거 (발사/재장전)", "RT 扳机 (射击/装弹)", "RT 扳機 (射擊/裝彈)");

        // Estado BSO
        p("BSO: desactivada", "BGM: off", "Musique : off", "Musik: aus", "Música: desativada", "Musica: off", "BGM: オフ", "배경음: 끄기", "背景音乐：关", "背景音樂：關");
        p("BSO: sin pista en almacenamiento (reimporta tu ZIP/carpeta con la banda sonora)",
                "BGM: no track found (re-import your ZIP/folder with soundtrack)",
                "Musique : piste introuvable (réimportez le ZIP/dossier avec la BO)",
                "Musik: keine Datei gefunden (ZIP/Ordner mit Soundtrack erneut importieren)",
                "Música: faixa não encontrada (reimporte seu ZIP/pasta com a trilha)",
                "Musica: traccia assente (reimporta il ZIP/cartella con la colonna sonora)",
                "BGM: 音源なし（サントラ入りZIP/フォルダを再インポート）",
                "배경음: 트랙 없음 (사운드트랙 포함 ZIP/폴더 다시 가져오기)",
                "背景音乐：未找到音轨（请重新导入含原声的 ZIP/文件夹）",
                "背景音樂：找不到音軌（請重新匯入含原聲的 ZIP/資料夾）");
        p("BSO: sonando", "BGM: playing", "Musique : lecture", "Musik: spielt", "Música: tocando", "Musica: in riproduzione", "BGM: 再生中", "배경음: 재생 중", "背景音乐：播放中", "背景音樂：播放中");
        p("BSO: en espera", "BGM: idle", "Musique : en attente", "Musik: bereit", "Música: em espera", "Musica: in attesa", "BGM: 待機中", "배경음: 대기 중", "背景音乐：待机", "背景音樂：待機");
        p("BSO: error", "BGM: error", "Musique : erreur", "Musik: Fehler", "Música: erro", "Musica: errore", "BGM: エラー", "배경음: 오류", "背景音乐：错误", "背景音樂：錯誤");
    }

    private Idioma() {}

    static int resolverIndiceAuto() {
        Locale loc = Locale.getDefault();
        String lang = loc.getLanguage() == null ? "" : loc.getLanguage().toLowerCase(Locale.ROOT);
        if (lang.startsWith("fr")) return FR;
        if (lang.startsWith("de")) return DE;
        if (lang.startsWith("es")) return ES;
        if (lang.startsWith("pt")) return PT_BR;
        if (lang.startsWith("it")) return IT;
        if (lang.startsWith("ja")) return JA;
        if (lang.startsWith("ko")) return KO;
        if (lang.startsWith("zh")) {
            String country = loc.getCountry() == null ? "" : loc.getCountry().toUpperCase(Locale.ROOT);
            String script = loc.getScript() == null ? "" : loc.getScript();
            if ("TW".equals(country) || "HK".equals(country) || "MO".equals(country) || "Hant".equalsIgnoreCase(script)) {
                return ZH_TW;
            }
            return ZH_CN;
        }
        return EN;
    }

    static int resolverIndiceI2(Context c) {
        if (c == null) return resolverIndiceAuto();
        int sel = Ajustes.language(c);
        if (sel >= 1 && sel <= NOMBRES_IDIOMAS.length) {
            return sel - 1;
        }
        return resolverIndiceAuto();
    }

    static String[] opciones(Context c) {
        String[] out = new String[NOMBRES_IDIOMAS.length + 1];
        out[0] = t(c, "Auto") + " (" + NOMBRES_IDIOMAS[resolverIndiceAuto()] + ")";
        System.arraycopy(NOMBRES_IDIOMAS, 0, out, 1, NOMBRES_IDIOMAS.length);
        return out;
    }

    static String[] opcionesCortas(Context c) {
        String[] out = new String[NOMBRES_IDIOMAS.length + 1];
        out[0] = t(c, "Auto");
        System.arraycopy(NOMBRES_IDIOMAS, 0, out, 1, NOMBRES_IDIOMAS.length);
        return out;
    }

    static String t(Context c, String es) {
        if (es == null) return "";
        int idx = resolverIndiceI2(c);
        if (idx == ES) return es;
        String[] row = TABLA.get(es);
        if (row != null && idx >= 0 && idx < row.length) {
            String val = row[idx];
            if (val != null && !val.isEmpty()) return val;
        }
        return es;
    }

    static String[] ta(Context c, String... items) {
        String[] out = new String[items.length];
        for (int i = 0; i < items.length; i++) {
            out[i] = t(c, items[i]);
        }
        return out;
    }
}

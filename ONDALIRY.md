# Ondaliry Music

Esta edição usa o fork que já importava links do Spotify. O projeto continua em Kotlin e Compose Multiplatform, com Room, DataStore, Media3 no Android e MPV no desktop. A licença GPL-3.0, os avisos e os créditos do SimpMusic e de maxrave-dev permanecem no projeto e na tela de créditos.

## Instalar e migrar no Android

**Mantenha o app anterior instalado até validar os dados.** O Android isola os dados por pacote. A versão de teste usa `com.ondaliry.music.dev`, a de distribuição usa `com.ondaliry.music` e a variante Vivo usa `com.ondaliry.music.vivo`. Uma instalação não herda os dados privados das outras. O namespace interno de Kotlin e as classes de componentes continuam compatíveis com o código existente.

1. No fork antigo, abra as configurações de cópia de segurança. Se quiser transferir as músicas baixadas pelo player, habilite a inclusão dos downloads. Crie uma cópia manual em uma pasta acessível e guarde outra cópia fora do aparelho. O ZIP pode conter dados de sessão. Mantenha-o privado.
2. Instale o APK de teste. Use o universal se não souber a arquitetura. Não instale as variantes em sequência. Todas têm o mesmo pacote de teste. A versão mínima é Android 8.0.
3. No Ondaliry recém-instalado, use **Restaurar seus dados** e escolha o ZIP do fork. A restauração existente substitui dados no destino, inclusive a pasta de downloads se esses itens estiverem no ZIP. Faça backup do destino antes se já houver conteúdo. Não restaure arquivos desconhecidos.
4. Reinicie o aplicativo, confira playlists, favoritos, histórico, preferências, downloads e sessões. Refaça o login quando necessário. Para restaurar a fila, mantenha **Salvar Última Reprodução** ativo. A troca entre teste e distribuição exige o mesmo procedimento de backup.
5. Selecione novamente os arquivos do dispositivo ou autorize a biblioteca. Permissões SAF, vínculos e caminhos de arquivo são específicos da instalação. Backups não levam os arquivos pessoais nem suas autorizações. Se os dados não aparecerem, preserve as duas instalações e o ZIP original.

O esquema do banco continua na versão 29. Não há conversão destrutiva de tabelas nesta alteração. O destino do backup automático no Android usa a subpasta Ondaliry Music em Downloads. Os atalhos apontam para o pacote de cada variante e as autoridades dos providers usam o identificador da instalação. Os esquemas antigos de links e autenticação continuam disponíveis para compatibilidade. Com dois apps que aceitam o mesmo link, confira qual deles o Android abre.

## Usar a biblioteca

- Em **Biblioteca → +**, escolha **Criar playlist** ou **Importar do Spotify**. O segundo item abre o formulário de link já usado pelas configurações. O atalho anterior e as opções do menu inicial foram mantidos.
- A importação consulta metadados e procura correspondências online no mecanismo existente. Não baixa áudio do Spotify. Mantém o progresso, o relatório, o cancelamento e a ordem de gravação. O cancelamento preserva o que já foi gravado. Páginas públicas podem vir truncadas. Itens sem dados utilizáveis, como entradas removidas, continuam no contador de ignorados.
- Quando há metadados, mas nenhuma correspondência, a faixa fica na lista com o ID do Spotify. **Adicionadas** inclui essas linhas. Use o menu da música e **Vincular arquivo local**. A mesma opção permite substituir ou desfazer o vínculo de uma faixa online. A posição, o título e o ID da linha são mantidos. Não há associação automática por semelhança de título.
- Dentro de uma playlist local ou importada, abra o menu da playlist e toque em **Adicionar músicas**. Escolha vários arquivos, explore o armazenamento ou digite a busca e toque em **Pesquisar online**. Marque as faixas e confirme. A busca online usa a primeira página do serviço existente.
- Em **Músicas locais**, filtre por título, artista ou álbum, alterne a ordenação, reproduza ou selecione faixas para uma playlist nova ou existente. A seleção pelo seletor do sistema funciona sem leitura ampla. **Explorar dispositivo** pede acesso ao MediaStore e observa alterações enquanto a janela está aberta. A permissão de mídia pode ser revogada nas configurações do Android.
- Arquivos apagados, incompatíveis ou sem permissão podem ser escolhidos novamente no menu da linha. Para uma faixa puramente local, use a substituição. Remover uma linha do app não apaga seu áudio. A nova fonte vale a partir da próxima preparação da faixa. O vínculo é por identificador de música no dispositivo e se aplica às demais playlists que usam esse mesmo ID.

## Limites e decisões técnicas

A mesma fila mantém os controles do serviço Media3. A fonte local usa a URI concedida, sem passar pelo resolvedor HTTP nem pelo cache de downloads. O sistema salva as permissões quando o provedor permite. As capas incorporadas são reduzidas e armazenadas no cache. O player e os codecs do aparelho determinam o suporte efetivo a MP3, FLAC, WAV, AAC, M4A, OGG, Opus e outros formatos. Arquivos de provedores em nuvem podem exigir internet. Para ouvir offline, escolha arquivos residentes no aparelho.

O app salva referências locais em preferências privadas. Não copia nem envia os áudios. O sistema existente de sincronização de biblioteca pode transferir metadados, sem a autorização de leitura de arquivos. A deduplicação usa identificadores. O mesmo arquivo exposto sob URIs diferentes pode aparecer mais de uma vez. Playlists vinculadas ao YouTube continuam com o fluxo de sincronização original. Use uma playlist local para misturar fontes. Uma lista com IDs exclusivos do dispositivo não é exportada diretamente para o YouTube. Reprodução local por Cast não foi implementada.

No desktop, a seleção permite escolher arquivos ou uma pasta. MPV usa o caminho local. Java Sound fornece metadados quando compatível, com nome do arquivo e pasta como alternativa. O perfil histórico do desktop foi preservado. Faça backup e evite abrir os dois apps ao mesmo tempo. O fork recebido não tem um aplicativo iOS compilável habilitado. O catálogo de ícones e o exemplo de plist em `branding/ios` ficam disponíveis para integração futura. A variante Vivo mudou de pacote e integrações específicas do fabricante podem depender do pacote antigo.

Os ícones, as variantes adaptativas, a abertura no Android moderno, a paleta e os recursos de marca usam o kit em `branding`. Foram removidas as consultas de versões e o fluxo de atualização e instalação por APK do SimpMusic. Permanecem a sincronização musical, as notificações de lançamentos de artistas, os serviços de letras e os créditos originais.

## Compilar

Use JDK 21, o Gradle Wrapper incluído, Android SDK Platform 37.2 e Build Tools 36.0.0. Configure ANDROID_HOME ou sdk.dir no local.properties. Deixe esse arquivo local e fora do controle de versão. Na raiz do projeto, em Linux ou macOS, execute

```sh
chmod +x gradlew
touch local.properties
./gradlew :spotify:jvmTest :data:jvmTest :composeApp:jvmTest --continue
./gradlew :androidApp:assembleDebug
python3 scripts/verify_ondaliry.py
```

No Windows use gradlew.bat no lugar de ./gradlew e crie local.properties se precisar. Os APKs ficam em `androidApp/build/outputs/apk/debug/`. Se a memória for limitada, use `--max-workers=1 --no-configuration-cache -Pkotlin.compiler.execution.strategy=in-process`. Para desenvolver no desktop, a tarefa é `:desktopApp:run`. Ela pode baixar componentes nativos.

A chave de depuração não serve para distribuição. Gere uma chave própria para versões de produção e guarde-a fora do código. Nenhuma credencial pessoal foi fornecida para a compilação. Não embuta segredos privados em BuildConfig ou no APK. Recursos externos que exigem credenciais próprias podem ficar indisponíveis.

Para redistribuir, mantenha os avisos, a licença e os créditos, identifique suas modificações e ofereça aos destinatários o código-fonte correspondente à versão entregue, com os scripts de compilação. Configure o repositório do fork em ONDALIRY_SOURCE_URL se for empacotar com Conveyor. Nenhuma publicação foi feita.

## Downloads divididos

Os arquivos divididos são alternativas aos downloads completos. Não é necessário baixar os dois formatos.

- **Código-fonte**. Extraia `Ondaliry-fonte-1.zip` e `Ondaliry-fonte-2.zip` na mesma pasta. Os conteúdos se complementam dentro de `Ondaliry-Music`. Abra a pasta que contém `settings.gradle.kts`.
- **APK ARM64**. Guarde `Ondaliry-ARM64.zip.001`, `.002` e `.003` juntos, sem mudar os nomes. Abra apenas o arquivo .001 em um extrator compatível com volumes, como 7-Zip ou ZArchiver, e extraia o APK. As três partes são necessárias. A versão universal completa já inclui ARM64.
- Se o navegador renomear algum volume, restaure os nomes indicados. As somas no arquivo SHA256SUMS.txt podem ser verificadas com `sha256sum` ou `Get-FileHash`.

## Onde revisar o código

| Parte | Arquivos principais |
|---|---|
| Biblioteca e criação | LibraryScreen.kt, CreateSheet.kt, LocalPlaylistScreen.kt e ModalBottomSheet.kt |
| Formulário e importação | SpotifyImportScreen.kt e SpotifyImportViewModel.kt |
| Catálogo local | DeviceAudio.kt, DeviceAudio.android.kt e DeviceAudio.jvm.kt |
| Roteamento de áudio | DeviceSource.kt, MergingMediaSourceFactory.kt, CrossfadeExoPlayerAdapter.kt e MpvPlayerAdapter.kt |
| Integridade da fila e dos dados | LocalPlaylistRepositoryImpl.kt, LocalPlaylistViewModel.kt, ModelToEntity.kt e StreamRepositoryImpl.kt |
| Marca e instalação | branding, recursos de androidApp, composeApp/icon, desktopApp/build.gradle.kts e conveyor.conf |
| Verificações | DeviceAudioTest.kt e scripts/verify_ondaliry.py |

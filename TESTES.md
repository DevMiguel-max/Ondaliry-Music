# Relatório de validação do Ondaliry Music

## Execução

Ambiente Linux, Microsoft OpenJDK 21, Gradle 9.8.1, Android SDK Platform 37.2 e Build Tools 36.0.0. O build usa a configuração de depuração do fork e não usa chaves de produção.

- **351 testes aprovados**, 2 ignorados e 0 com erro ou falha nos relatórios XML do Gradle.
- **3 verificações Python aprovadas**, contabilizadas separadamente.
- **APK de teste** gerado pela tarefa `:androidApp:assembleDebug`. As assinaturas foram verificadas com `apksigner verify --verbose`. O `aapt dump badging` confirmou o nome Ondaliry Music, o pacote `com.ondaliry.music.dev`, a versão 2.7.0-dev e o SDK mínimo 26. A verificação dos DEX procurou referências ao atualizador antigo.
- A compilação emitiu avisos de depreciação, dependências Skiko e bibliotecas nativas empacotadas sem remoção de símbolos. Não foi gerado um pacote de distribuição.

```sh
./gradlew :androidApp:assembleDebug :composeApp:jvmTest jvmTest :media-jvm:test :media3:testDebugUnitTest :media3-ui:testDebugUnitTest --continue --no-configuration-cache --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process
./gradlew :crashlytics:testDebugUnitTest :crashlytics-empty:testDebugUnitTest :desktopApp:compileKotlinJvm --continue --no-configuration-cache --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process
python3 scripts/verify_ondaliry.py
```

| Módulo | Tarefa | Aprovados | Ignorados | Falhas ou erros |
|---|---|---:|---:|---:|
| composeApp | jvmTest | 108 | 0 | 0 |
| data | jvmTest | 49 | 0 | 0 |
| domain | jvmTest | 64 | 0 | 0 |
| media-jvm | test | 5 | 0 | 0 |
| media3 | testDebugUnitTest | 30 | 0 | 0 |
| media3-ui | testDebugUnitTest | 1 | 0 | 0 |
| aiService | jvmTest | 5 | 0 | 0 |
| discord | jvmTest | 2 | 0 | 0 |
| kotlinYtmusicScraper | jvmTest | 22 | 0 | 0 |
| listenTogether | jvmTest | 12 | 2 | 0 |
| loginSync | jvmTest | 9 | 0 | 0 |
| lyricsService | jvmTest | 40 | 0 | 0 |
| spotify | jvmTest | 2 | 0 | 0 |
| crashlytics | testDebugUnitTest | 1 | 0 | 0 |
| crashlytics-empty | testDebugUnitTest | 1 | 0 | 0 |

## Alcance dos testes

Os dois testes ignorados já vêm marcados com `@Ignore` no projeto. Eles dependem de servidores reais do Listen Together. As nove verificações novas em DeviceAudioTest passaram. Não foram usados logins nem abertas salas externas.

A inspeção do APK não encontrou os endpoints de atualização do SimpMusic ou a implementação de seu repositório de versões. Os únicos métodos encontrados com o nome genérico `checkForUpdate` pertencem à interface `IDistributionApi` e à implementação inativa `NoOpDistributionApi` da dependência Sentry. Não há novo atualizador configurado. Essa análise é estática e não substitui a captura de tráfego no aparelho.

Os testes JVM novos estão em `composeApp/src/jvmTest/kotlin/com/maxrave/simpmusic/ui/screen/library/DeviceAudioTest.kt`. Usam repositório simulado, respostas de metadados do Spotify e o serializador de faixas do projeto. Exercitam a página autorizada, fallback em erro, cancelamento, criação e adição individual e em lote, ordem, busca, ordenação, duplicatas, representação de músicas sem correspondência, rotas de reprodução e persistência lógica de uma fila mista. A substituição usa um mapa simulado. Não acessam contas, arquivos pessoais ou o Spotify real.

O script `python3 scripts/verify_ondaliry.py` verifica a identidade e as permissões no código, a ausência de referências conhecidas ao atualizador e o hash do esquema original. Em SQLite temporário cria as tabelas de músicas, playlists e posições do esquema 29, reabre uma playlist, acrescenta faixas híbridas e confere a ordem, favoritos, tempo ouvido e chaves estrangeiras. A versão não mudou. Este teste de compatibilidade não executa migrações históricas do Room ou a restauração de um backup real.

## Validação manual pendente

Sem aparelho conectado ou emulador Android nesta execução. Também não houve login em uma conta real, instalação de pacote desktop ou compilação do alvo iOS. Para homologar em dispositivo, use arquivos e playlists que você tem autorização para acessar.

| Cenário | Como conferir | Resultado esperado |
|---|---|---|
| Instalação paralela | Instalar o APK, abrir o launcher e alternar os ícones nas configurações | Nome Ondaliry Music, ícone do kit, atalhos e aplicativo anterior preservados |
| Backup | Restaurar em instalação vazia e reiniciar | Mesmas playlists, posições, histórico e configurações do backup |
| Biblioteca | Usar o botão +, criar lista, importar link público e testar o atalho antigo | Mesmo formulário, progresso e lista atualizada |
| Spotify | Importar playlist autorizada com item sem correspondência, repetir e cancelar uma importação | Relatório, ordem e identificação estáveis, sem adicionar cópias idênticas |
| Acesso | Negar leitura de mídia e abrir o seletor de documentos | O seletor de arquivos continua disponível |
| Áudio | Escolher vários formatos, incluir música sem tags e pesquisar por álbum | Metadados e capa quando disponíveis, título alternativo para arquivos sem tags |
| Arquivo substituído | Vincular em uma linha, trocar de arquivo e desvincular | Mesma linha, metadados e identificador, nova origem na próxima preparação |
| Offline | Tocar arquivo residente no aparelho em modo avião e com tela bloqueada | Áudio e controles funcionando, sem stream para a faixa local |
| Fila | Alternar online e local, repetir, embaralhar e reiniciar com restauração ativada | Ordem persistida e controles ativos na notificação |
| Falha de leitura | Mover arquivo, revogar permissão e depois substituir | Linha preservada, aviso e possibilidade de corrigir o vínculo |
| Privacidade | Remover música de uma playlist e revisar o arquivo original | Arquivo permanece intacto |
| Rede | Monitorar inicialização e configurações | Sem consultas de versões do SimpMusic ou instalação de APK |

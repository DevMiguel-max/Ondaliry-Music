# Ondaliry Music • versões de teste para computador

## Qual arquivo usar

Escolha só um pacote. Os três pacotes Linux e o ZIP Windows foram feitos para processadores x86-64 (Intel e AMD). Não é preciso instalar Java separadamente nesses pacotes.

**Windows 10 e Windows 11**. Extraia todo o ZIP numa pasta curta, por exemplo, uma pasta Ondaliry no seu perfil. Abra **Ondaliry Music.exe**. Mantenha o executável junto às pastas runtime, lib e mpv. Há um Diagnostico.cmd para conferir o player e um Compatibilidade.cmd para problemas com vídeo. É um executável de teste sem certificado de editor. Confira o SHA-256 e não desative a proteção do Windows. A conta do usuário pode receber os protocolos simpmusic e wordbyword usados na autenticação e nos links.

**Linux com Flatpak**. Opção para evitar dependência direta da versão da glibc do sistema. Requer Flatpak instalado, uma sessão gráfica com X11 ou XWayland e o ambiente Freedesktop 25.08. Caso já use o Flathub para esse usuário, instale o ambiente e o pacote local com

```sh
flatpak install --user flathub org.freedesktop.Platform//25.08
flatpak install --user ./Ondaliry-Linux-x64.flatpak
flatpak run com.ondaliry.music
```

O pacote não foi publicado no Flathub. O programa usa rede para as funções online, áudio, aceleração gráfica e leitura da pasta Música. O perfil do Flatpak é separado do perfil portátil. Se uma pasta de músicas não aparecer, conceda acesso de leitura apenas a ela pelo gerenciador de permissões. O isolamento pode afetar integrações com navegador, login ou bandeja.

**Linux com AppImage**. Salve o arquivo num volume que permita execução. No diretório de download, rode

```sh
chmod +x Ondaliry-x86_64.AppImage
./Ondaliry-x86_64.AppImage
```

Sem FUSE, use `./Ondaliry-x86_64.AppImage --appimage-extract-and-run`. Acrescente `--software` para contornar problemas gráficos ou `--check` para testar o carregamento de Java e MPV. O modo de extração usa cerca de 365 MiB temporários. Para o atalho persistente no menu, prefira o arquivo tar.gz.

**Linux portátil com tar.gz**. Extraia e execute os comandos abaixo. O último adiciona um atalho opcional ao menu do usuário.

```sh
tar -xzf Ondaliry-Linux-x64.tar.gz
cd "Ondaliry Music"
./ondaliry --check
./ondaliry
./instalar-menu.sh
```

AppImage e tar.gz têm como alvo sistemas com glibc 2.35 ou superior, fontes, bibliotecas X11 e áudio do sistema. Isso inclui, em princípio, Ubuntu 22.04+, Mint 21+, Debian 12+ e Fedora recente. Com o tar.gz é possível tentar `./ondaliry --system` com Java 21+ e libmpv da distribuição. O lançador seleciona essa opção em ARM64 de forma experimental. Não há garantia para versões antigas de glibc, musl puro, ARM64, 32 bits, sessões sem X11 ou outras arquiteturas.

## Perfil e migração

Feche o programa anterior e faça uma cópia da pasta .simpmusic do usuário antes de começar. As versões portáteis reaproveitam o perfil desktop anterior. Não abra duas versões sobre o mesmo perfil. O backup Android não foi testado para migração ao desktop. Arquivos de música originais e permissões não são transferidos com o programa. Para a importação de metadados, use Biblioteca → + → Importar do Spotify. Para arquivos próprios, use Músicas locais.

## O que foi verificado
 
- Nesta rodada, 113 testes JVM passaram sem falhas ou exclusões. Foram 108 em :composeApp:jvmTest e cinco em :media-jvm:test. Para repetir, execute `./gradlew :composeApp:jvmTest --rerun :media-jvm:test --rerun`.

- Gradle 9.8.1, JDK 21 e tarefa :desktopApp:stagePortable concluída. A compilação trouxe aviso de versões diferentes de Skiko. Foi usado o conjunto de bibliotecas resolvido pelo Gradle do fork.
- 248 JARs em ordem idêntica, com comparação SHA-256 entre o ZIP e o tar.gz. Não houve troca da base do aplicativo ou da implementação do Spotify.
- Windows compilado com MinGW-w64. Validação do ZIP, arquitetura PE x64 do executável e do Java, subsistema gráfico, ícone, manifesto, carregador e biblioteca MPV. Ainda falta abrir em Windows 10 e 11 reais, incluindo teste de áudio, autenticação e troca de faixas.
- Linux Debian 13 x86-64 em tela virtual X11. A janela Ondaliry Music abriu na tela inicial. MPV API 2.5 carregado. Modo gráfico por software, diagnóstico e criação do atalho em pasta de teste verificados. AppImage aberto em modo de extração, sem testar montagem FUSE.
- Um arquivo WAV silencioso e temporário com nome acentuado foi reproduzido até o fim pelo MPV do pacote, com saída nula. Não houve teste com alto-falantes, login real ou serviço de streaming. Houve falhas de acesso à rede e indisponibilidade de bandeja na sessão virtual.
- Flatpak x86-64 exportado e reimportado em repositório OSTree temporário. O commit 6934f7c03de808fd3e64ec3cfa9af2b9439800a0f034ff6c23c19bae120bfbd4 foi preservado. A abertura dentro do ambiente Flatpak não foi testada.
- O teste das versões de computador não substitui a validação em cada distribuição, hardware e sistema operacional. O relatório TESTES.md registra a rodada anterior do projeto.

## Recompilar

Veja também DESKTOP.md. A tarefa stagePortable gera o conjunto de JARs em desktopApp/build/portable. No Linux com MinGW-w64, JDK 21, Gradle Wrapper, Python 3.12+, squashfs-tools, curl, SDK Android e Flatpak, execute a partir da raiz do projeto

```sh
chmod +x gradlew
./gradlew --no-configuration-cache -I scripts/desktop/runtime.gradle :desktopApp:stagePortable
python3 scripts/desktop/package.py --keep-linux build/AppDir
sh scripts/desktop/appimage.sh build/AppDir build/desktop/Ondaliry-x86_64.AppImage
python3 scripts/desktop/flatpak.py build/AppDir build/desktop/Ondaliry-Linux-x64.flatpak
python3 scripts/desktop/verify.py build/desktop
python3 scripts/desktop/test_audio.py build/AppDir
```

Use uma pasta AppDir nova ou vazia. O script de AppImage cria o arquivo .desktop usado também na exportação Flatpak. Os hashes dos downloads estão fixados em scripts/desktop. O pacote MPV de Linux publicado no repositório de binários do projeto mudou em relação ao valor do script Conveyor antigo. A montagem portátil usa o digest SHA-256 do artefato atual verificado nos metadados da release. O código de origem do lançador Windows está em launch.c. O aplicativo segue a GPL-3.0. Antes de redistribuir, verifique as licenças e a disponibilidade do código correspondente de todos os componentes incluídos.

# Anachronism

Minecraft Java Edition 1.20.1 向けに、後続バージョンの建材や装備を選んで移植する Forge Mod です。

## 0.1.0-alpha.1

Minecraft 1.20.1 と Forge 47.3.0 を対象にしています。クライアントとサーバーの両方の mods ディレクトリに同じ Jar を配置してください。初期版のため、新規ワールドでの試用を推奨します。

- 専用の Anachronism タブから建材29種と銅関連アイテム11種を利用できます。
- 石切台に雪ブロック、氷塊、凝灰岩、方解石を入れると、各素材の建材を選べます。ハーフブロックは素材1個から2個作れます。
- 銅インゴットを使って通常の道具・防具と同じ配置で銅製品を作れます。銅塊9個とインゴット1個は相互変換できます。馬鎧は上段の右に1個、中段に3個、下段の左右に各1個の銅インゴットを置きます。
- 装備性能やレシピは暫定仕様です。メイスと槍は計算テストのみで、まだゲーム内に登場しません。

## 開発環境

Python 3.10 以上（python コマンド）、JDK 17、Gradle 8.8、Minecraft Forge 47.3.0 を使用します。初回ビルドには依存関係を取得できるネットワーク環境が必要です。

```sh
gradle build
```

ビルドには戦闘計算のテストが含まれます。計算部分だけを検証する場合は、リポジトリ直下で次のコマンドを実行できます。

```sh
javac --release 17 -d out src/main/java/com/oz_coden/anachronism/combat/MaceMath.java src/main/java/com/oz_coden/anachronism/combat/SpearMath.java src/test/java/com/oz_coden/anachronism/combat/MaceMathTest.java src/test/java/com/oz_coden/anachronism/combat/SpearMathTest.java
java -cp out com.oz_coden.anachronism.combat.MaceMathTest
java -cp out com.oz_coden.anachronism.combat.SpearMathTest
```

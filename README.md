# Anachronism

Minecraft Java Edition 1.20.1 向けに、後続バージョンの建材や装備を選んで移植する Forge Mod です。

## 開発状況

現在は登録処理と計算ロジックの開発段階です。プレイ用の配布版はまだありません。

- 雪レンガ、氷塊レンガ、磨かれた方解石、磨かれた凝灰岩、凝灰岩レンガの各系統に通常ブロック・階段・ハーフブロック・塀を登録します。
- 銅塊、剣とツール、防具、馬鎧の計11アイテムを登録します。装備性能は暫定値です。
- メイスの落下攻撃と槍の速度補正は単体テスト用の計算処理です。武器のゲーム内実装は未完了で、槍の式は試作です。

テクスチャ、ブロックモデル、翻訳、レシピ、ドロップ、クリエイティブタブへの統合は未完了です。

## 開発環境

JDK 17、Gradle 8.8、Minecraft Forge 47.3.0 を使用します。初回ビルドには依存関係を取得できるネットワーク環境が必要です。

```sh
gradle build
```

ビルドには戦闘計算のテストが含まれます。計算部分だけを検証する場合は、リポジトリ直下で次のコマンドを実行できます。

```sh
javac --release 17 -d out src/main/java/com/oz_coden/anachronism/combat/MaceMath.java src/main/java/com/oz_coden/anachronism/combat/SpearMath.java src/test/java/com/oz_coden/anachronism/combat/MaceMathTest.java src/test/java/com/oz_coden/anachronism/combat/SpearMathTest.java
java -cp out com.oz_coden.anachronism.combat.MaceMathTest
java -cp out com.oz_coden.anachronism.combat.SpearMathTest
```

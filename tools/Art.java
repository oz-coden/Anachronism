import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import java.util.Random;

/** Reproducible original pixel art, drawn directly into ARGB tiles. */
public class Art {
    static File root;
    static BufferedImage tile;
    static final Random rng = new Random(47);
    static void start(int w,int h){tile=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);}
    static void write(String path) throws Exception {
        File f=new File(root,path+".png");
        f.getParentFile().mkdirs();
        ImageIO.write(tile,"png",f);
    }
    static int clamp(int c){return Math.max(0,Math.min(255,c));}
    static void dot(int x,int y,int c,int shift){
        if(x<0||y<0||x>=tile.getWidth()||y>=tile.getHeight())return;
        tile.setRGB(x,y,0xff000000|clamp((c>>16)+shift)<<16|clamp((c>>8&255)+shift)<<8|clamp((c&255)+shift));
    }
    static void stone(String name,int color,int style) throws Exception {
        start(16,16);
        for(int y=0;y<16;y++)for(int x=0;x<16;x++){
            int u=style==0?(x+4*(y/4%2))%8:x, v=style==0?y%4:y;
            int ring=Math.min(Math.min(x,y),Math.min(15-x,15-y));
            int light=style==0?(u==7||v==3?-35:v==0?20:u==0?9:-3):
                      ring==0?-32:ring==1?(x+y<15?20:-14):0;
            if(style==2 && ring>2){
                int r=Math.abs(2*x-15)+Math.abs(2*y-15);
                light=r==10||r==4?-53:r==8?22:-8;
            }
            dot(x,y,color,light+rng.nextInt(15)-7+(x+y)%4);
        }
        write("block/"+name);
    }
    static void sprite(String name,String... rows) throws Exception {
        start(16,16);
        int oy=(16-rows.length)/2, ox=(16-rows[0].length())/2;
        for(int pass=0;pass<2;pass++)for(int i=0;i<rows.length;i++)
            for(int j=0;j<rows[i].length();j++){
                char ch=rows[i].charAt(j);
                if(ch=='.')continue;
                int x=ox+j,y=oy+i;
                if(pass==0){
                    for(int a=-1;a<2;a++)for(int b=-1;b<2;b++)dot(x+a,y+b,0x482634,0);
                } else dot(x,y,switch(ch){
                    case '+'->0xffd291; case '-'->0xa84e38; case 'o'->0x4fc2a4;
                    case '|'->0x945339; default->0xe78850;
                },0);
            }
        write("item/copper_"+name);
    }
    public static void main(String[] args) throws Exception {
        root=new File(args[0],"assets/anachronism/textures");
        stone("snow_bricks",0xd7edf7,0);
        stone("packed_ice_bricks",0x78afe8,0);
        stone("polished_calcite",0xe4dad2,1);
        stone("polished_tuff",0x747f79,1);
        stone("tuff_bricks",0x66736e,0);
        stone("chiseled_tuff",0x808979,2);
        stone("chiseled_tuff_bricks",0x5c6964,2);
        stone("chiseled_packed_ice",0x84c9ed,2);
        sprite("nugget","..++#.",".++##-","###-#-","-##--.",".---..");
        sprite("sword","...........++","..........++#",".........++#-","........++#-.",".......++#-..","......++#-...","..+..++#-....","..##++#-.....","...#o#-......","...|###......","..|..-#......",".|...........","o............");
        sprite("pickaxe",".....++#.....","......++##...",".......++###.","........###-.",".......|.-##-","......|...-#-",".....|.....#-","....|.......-","...|.........","..|..........",".|...........","o............");
        sprite("axe","......+++....",".....++###...","....++######.","...++####o###","...+###-.-##-","....##-.|.--.",".....-.|.....","......|......",".....|.......","....|........","...|.........","..|..........",".|...........","o............");
        sprite("shovel",".........+++.","........++##-",".......++###-",".......+###-.",".......##--..","......|......",".....|.......","....|........","...|.........","..|..........",".|...........","o............");
        sprite("hoe","....++++.....","......####...","........#o#..","........|#-..",".......|.....","......|......",".....|.......","....|........","...|.........","..|..........",".|...........","o............");
        sprite("helmet","..++++++##..",".++########.","++#########-","+###oooo###-","##-......##-","##-......##-","#-........#-","--........--");
        sprite("chestplate","+++......###","+++#....###-","+###oooo###-","###########-",".+########-.",".###+##-##-.",".###-##-##-.",".-#######--.",".####oo###-.",".----------.");
        sprite("leggings","++++##oo###-","###########-","##-######---","##-##..####-","##-##..####-","##-##..####-","#+###..#+##-","##-##..##-#-","##-##..##-#-","-----..-----");
        sprite("boots",".++++...+++#.",".###-...###-.",".###-...###-.",".#oo-...#oo-.","++##-...####-","####-...####-","-----...-----");
        sprite("horse_armor",".........+.#.","........++##.",".......+#o##-",".......##.-##",".+++###-#..--","++#oooo##....","########-....","#--####--....","#..----.#....","-.......-....");
        for(String path:new String[]{"models/armor/copper_layer_1","models/armor/copper_layer_2","entity/horse/armor/horse_armor_copper"}){
            boolean horse=path.startsWith("entity");
            start(64,horse?64:32);
            for(int y=0;y<tile.getHeight();y++)for(int x=0;x<64;x++){
                if(horse && y>35)continue;
                if(!horse && y>=8 && y<16 && x>=8 && x<16 && y>=10 && y<=14)continue;
                if(!horse && x>=32 && y<16)continue;
                int c=y%8==7?0x713e3c:y%8==6?0x53ac96:0xcc7046;
                dot(x,y,c,(x%4==0?18:0)+rng.nextInt(10)-5);
            }
            write(path);
        }
        var list = new File(args[0],"textures.list").toPath();
        for(String path : java.nio.file.Files.readAllLines(list)){
            if(!new File(root,path+".png").exists()) metal(path);
        }
        java.nio.file.Files.delete(list);
    }

    static void metal(String path) throws Exception {
        int copper=path.contains("oxidized")?0x479586:path.contains("weathered")?0x699779:
            path.contains("exposed")?0xab795e:0xcf7953;
        boolean item=path.startsWith("item/");
        start(16,16);
        for(int y=0;y<16;y++)for(int x=0;x<16;x++){
            int d=Math.min(Math.min(x,15-x),Math.min(y,15-y));
            int c=copper, shade=d==0?-63:d==1?32:0;
            if(path.contains("grate")||path.contains("trapdoor")){
                if(d>1&&x%4>0&&y%4>0)continue;
            }else if(path.contains("bars")){
                if(x%5>1&&y!=3&&y!=12)continue;
                shade=x%5==0?27:-38;
            }else if(path.contains("chain")){
                if(item){
                    if(Math.abs(x+y-15)>3||Math.abs(x+y-15)<2&&x%5!=0)continue;
                }else if(x%3==1&&y%5>0)continue;
                shade=x%3==0?30:-50;
            }else if(path.contains("lantern")){
                if(item&&(x<3||x>12||y<3&&(x<6||x>9)))continue;
                if(x>4&&x<11&&y>6&&y<13)c=0x83f5dc;
            }else if(path.contains("torch")){
                if(x<7||x>8||y<6)continue;
                if(y<9)c=0x83f5dc;
            }else if(path.contains("door")){
                if(item&&(x<4||x>11))continue;
                if(item?y>1&&y<7&&x>4&&x<11:path.endsWith("top")&&d>2){
                    if(x!=7&&x!=8)continue;
                }else if(x==3||x==12)shade=-40;
            }else if(path.contains("bulb")){
                if(d>=3)c=path.contains("_lit")?0xffdb80:0x493a39;
                if(d==1&&path.contains("powered"))c=0xff3830;
            }else if(path.contains("chest")){
                if(y==5||y==6)shade=-72;
                if(path.endsWith("front")&&x>=6&&x<=9&&y>=4&&y<=9)c=0xffd87d;
            }else if(path.contains("crafter")){
                c=d<2?0x504e53:0xaba49b;
                if(path.contains("top")&&d>=2)c=x%4==1||y%4==1?0x533533:0xcb8550;
                if(path.contains("front")&&d>=4)c=0x322b34;
                if(d==2&&(path.endsWith("triggered")||path.endsWith("crafting")))c=0xf74226;
            }else if(Math.abs(2*x-15)+Math.abs(2*y-15)==12)shade=-65;
            dot(x,y,c,shade+rng.nextInt(19)-9);
        }
        write(path);
    }
}

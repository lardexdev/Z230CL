package javax.microedition.lcdui.game;
import javax.microedition.lcdui.*;
public class TiledLayer extends Layer {
    private final int cols,rows,tileW,tileH;
    private final Image image; private final int[][] cells;
    private final java.util.Map<Integer,int[][]> animated=new java.util.HashMap<>();
    private int nextAnimated=-1;
    public TiledLayer(int cols,int rows,Image img,int tw,int th){
        super(cols*tw,rows*th);this.cols=cols;this.rows=rows;image=img;tileW=tw;tileH=th;
        cells=new int[rows][cols];
    }
    public void setCell(int col,int row,int idx){cells[row][col]=idx;}
    public int getCell(int col,int row){return cells[row][col];}
    public void fillCells(int col,int row,int numCols,int numRows,int idx){
        for(int r=row;r<row+numRows;r++)for(int c=col;c<col+numCols;c++)cells[r][c]=idx;
    }
    public int createAnimatedTile(int staticIdx){
        int id=nextAnimated--; animated.put(id,new int[][]{{staticIdx}}); return id;
    }
    public void setAnimatedTile(int animatedIdx,int staticIdx){animated.put(animatedIdx,new int[][]{{staticIdx}});}
    public int getAnimatedTile(int animatedIdx){int[][] a=animated.get(animatedIdx);return a==null?0:a[0][0];}
    public int getCellWidth(){return tileW;} public int getCellHeight(){return tileH;}
    public int getColumns(){return cols;} public int getRows(){return rows;}
    @Override public void paint(Graphics g){
        if(!isVisible())return;
        int imgCols=image.getWidth()/tileW;
        for(int r=0;r<rows;r++)for(int c=0;c<cols;c++){
            int idx=cells[r][c];
            if(idx<0)idx=getAnimatedTile(idx);
            if(idx==0)continue;
            int t=idx-1;
            g.drawRegion(image,(t%imgCols)*tileW,(t/imgCols)*tileH,tileW,tileH,0,
                    x+c*tileW,y+r*tileH,Graphics.LEFT|Graphics.TOP);
        }
    }
}

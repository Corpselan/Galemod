package gale.engine.font;

public interface IFontRenderer {
   float getFontHeight();

   int getStringWidth(String str);

   int drawString2(String str, float f, float f2, int n);
}

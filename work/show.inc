typedef struct {double x,y,w,h;} Rect;
#define RESP(o,s) ((_Bool(*)(P,P,P))msg)(o,sel("respondsToSelector:"),sel(s))
static P context,layer;
static void show(P player){
 P ca=dlopen("/System/Library/Frameworks/QuartzCore.framework/QuartzCore",2);
 P cc=cls("CAContext"),dc=cls("CADisplay");
 P disp=RESP(dc,"mainDisplay")?O(dc,"mainDisplay"):0;
 U did=RESP(disp,"displayId")?FN(U,disp,"displayId"):1;
 Rect rect={0,0,1920,1080};
 if(RESP(disp,"bounds"))rect=FN(Rect,disp,"bounds");
 printf("display id=%u w=%.0f h=%.0f remote=%d\n",did,rect.w,rect.h,RESP(cc,"remoteContextWithOptions:"));fflush(0);
 P opts=O(cls("NSMutableDictionary"),"dictionary");
 P *dk=dlsym(ca,"kCAContextDisplayId"),*ik=dlsym(ca,"kCAContextIgnoresHitTest");
 P number=M(P,cls("NSNumber"),"numberWithUnsignedInt:",U)did);
 P yes=M(P,cls("NSNumber"),"numberWithBool:",_Bool)1);
 if(dk)M(void,opts,"setObject:forKey:",P,P)number,*dk);
 if(ik)M(void,opts,"setObject:forKey:",P,P)yes,*ik);
 if(RESP(cc,"remoteContextWithOptions:"))context=ONE(cc,"remoteContextWithOptions:",opts);
 if(!context&&RESP(cc,"contextWithOptions:"))context=ONE(cc,"contextWithOptions:",opts);
 layer=ONE(cls("AVPlayerLayer"),"playerLayerWithPlayer:",player);
 printf("context=%d layer=%d level=%d displayKey=%d\n",!!context,!!layer,RESP(context,"setLevel:"),!!dk);fflush(0);
 if(!context||!layer)return;
 if(rect.w<1||rect.h<1)rect=(Rect){0,0,1920,1080};
 if(RESP(context,"setLevel:"))M(void,context,"setLevel:",float)1000.f);
 P root=O(cls("CALayer"),"layer");
 M(void,root,"setFrame:",Rect)rect);
 M(void,layer,"setFrame:",Rect)rect);
 ONE(root,"addSublayer:",layer);
 ONE(context,"setLayer:",root);
 O(cls("CATransaction"),"flush");
}

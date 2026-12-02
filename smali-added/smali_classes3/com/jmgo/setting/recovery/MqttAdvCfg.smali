.class public final Lcom/jmgo/setting/recovery/MqttAdvCfg;
.super Lcom/jmgo/setting/module/ModuleView;
.source "MqttAdvCfg.java"


# direct methods
.method public constructor <init>(Landroid/content/Context;)V
    .locals 0

    invoke-direct {p0, p1}, Lcom/jmgo/setting/module/ModuleView;-><init>(Landroid/content/Context;)V

    return-void
.end method


# virtual methods
.method public onCreateView(Landroid/view/LayoutInflater;)Landroid/view/View;
    .locals 3

    const v0, 0x7f0d0180

    const/4 v1, 0x0

    const/4 v2, 0x0

    invoke-virtual {p1, v0, v1, v2}, Landroid/view/LayoutInflater;->inflate(ILandroid/view/ViewGroup;Z)Landroid/view/View;

    move-result-object p1

    return-object p1
.end method

.method public onViewCreated(Landroid/view/View;)V
    .locals 0

    invoke-static {p0, p1}, Lcom/jmgo/setting/mqtt/MqttUi;->populateAdvanced(Ljava/lang/Object;Landroid/view/View;)V

    return-void
.end method

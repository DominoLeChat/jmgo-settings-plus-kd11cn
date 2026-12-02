.class public final Lcom/jmgo/setting/recovery/MemcSpeedItem;
.super Ljava/lang/Object;
.source "MemcSpeedItem.java"

# L1: "Extreme Speed MEMC" (DLP index 0x3b3) added to the Video page. Availability logic = official setSpeedMEMCStatus.

# static fields
.field static volatile sItem:Lcom/jmgo/setting/widget/ConfigItem;


# direct methods
.method private constructor <init>()V
    .locals 0

    invoke-direct {p0}, Ljava/lang/Object;-><init>()V

    return-void
.end method

.method public static self(Landroid/content/Context;)Landroid/content/Context;
    .locals 0

    return-object p0
.end method

.method static readState(Landroid/content/Context;)Z
    .locals 3

    const/4 v0, 0x0

    :try_start_0
    invoke-static {p0}, Lcom/jmgo/systemlibrary/projector/ApiDlpManager;->getInstance(Landroid/content/Context;)Lcom/jmgo/systemlibrary/projector/ApiDlpManager;

    move-result-object v1

    const/16 v2, 0x3b3

    invoke-virtual {v1, v2}, Lcom/jmgo/systemlibrary/projector/ApiDlpManager;->get(I)I

    move-result v1
    :try_end_0
    .catchall {:try_start_0 .. :try_end_0} :catchall_0

    const/4 v2, 0x1

    if-ne v1, v2, :cond_0

    move v0, v2

    :cond_0
    return v0

    :catchall_0
    move-exception v1

    return v0
.end method

.method static writeState(Landroid/content/Context;Z)V
    .locals 3

    :try_start_0
    invoke-static {p0}, Lcom/jmgo/systemlibrary/projector/ApiDlpManager;->getInstance(Landroid/content/Context;)Lcom/jmgo/systemlibrary/projector/ApiDlpManager;

    move-result-object v0

    const/16 v1, 0x3b3

    invoke-virtual {v0, v1, p1}, Lcom/jmgo/systemlibrary/projector/ApiDlpManager;->set(II)I

    const-string v0, "VideoPage"

    const-string v1, "extremeMemc: set 0x3b3"

    invoke-static {v0, v1}, Landroid/util/Log;->i(Ljava/lang/String;Ljava/lang/String;)I
    :try_end_0
    .catchall {:try_start_0 .. :try_end_0} :catchall_0

    return-void

    :catchall_0
    move-exception v0

    return-void
.end method

.method public static status(Landroid/content/Context;)V
    .locals 9

    .line 1
    sget-object v0, Lcom/jmgo/setting/data/video/PictureModeLivedata;->Companion:Lcom/jmgo/setting/data/video/PictureModeLivedata$Companion;

    invoke-static {p0}, Lcom/jmgo/setting/recovery/MemcSpeedItem;->self(Landroid/content/Context;)Landroid/content/Context;

    move-result-object v1

    invoke-virtual {v0, v1}, Lcom/jmgo/setting/data/video/PictureModeLivedata$Companion;->getInstance(Landroid/content/Context;)Lcom/jmgo/setting/data/video/PictureModeLivedata;

    move-result-object v0

    invoke-virtual {v0}, Lcom/jmgo/setting/data/video/PictureModeLivedata;->getPictureModeBean()Lcom/jmgo/setting/data/video/PictureModeBean;

    move-result-object v0

    invoke-virtual {v0}, Lcom/jmgo/setting/data/video/PictureModeBean;->getAntiRainbowMoire()I

    move-result v0

    const/4 v1, 0x0

    const/4 v2, 0x1

    if-eq v0, v2, :cond_0

    const/4 v0, 0x1

    goto :goto_0

    :cond_0
    const/4 v0, 0x0

    .line 2
    :goto_0
    sget-object v3, Lcom/jmgo/setting/data/video/LowLatencyData;->Companion:Lcom/jmgo/setting/data/video/LowLatencyData$Companion;

    invoke-static {p0}, Lcom/jmgo/setting/recovery/MemcSpeedItem;->self(Landroid/content/Context;)Landroid/content/Context;

    move-result-object v4

    invoke-virtual {v3, v4}, Lcom/jmgo/setting/data/video/LowLatencyData$Companion;->getInstance(Landroid/content/Context;)Lcom/jmgo/setting/data/video/LowLatencyData;

    move-result-object v3

    invoke-virtual {v3}, Lcom/jmgo/setting/base/BaseLiveData;->getData()Ljava/lang/Object;

    move-result-object v3

    check-cast v3, Lcom/jmgo/setting/data/video/LowLatencyBean;

    const/4 v4, 0x0

    if-eqz v3, :cond_1

    invoke-virtual {v3}, Lcom/jmgo/setting/data/video/LowLatencyBean;->getLowLatency()I

    move-result v3

    invoke-static {v3}, Ljava/lang/Integer;->valueOf(I)Ljava/lang/Integer;

    move-result-object v3

    goto :goto_1

    :cond_1
    move-object v3, v4

    :goto_1
    if-nez v3, :cond_2

    goto :goto_3

    .line 3
    :cond_2
    invoke-virtual {v3}, Ljava/lang/Integer;->intValue()I

    move-result v5

    if-ne v5, v2, :cond_3

    :goto_2
    const/4 v3, 0x1

    goto :goto_5

    :cond_3
    :goto_3
    const/4 v5, 0x2

    if-nez v3, :cond_4

    goto :goto_4

    :cond_4
    invoke-virtual {v3}, Ljava/lang/Integer;->intValue()I

    move-result v3

    if-ne v3, v5, :cond_5

    goto :goto_2

    :cond_5
    :goto_4
    const/4 v3, 0x0

    :goto_5
    xor-int/2addr v3, v2

    .line 4
    sget-object v5, Lcom/jmgo/setting/data/video/AisrData;->Companion:Lcom/jmgo/setting/data/video/AisrData$Companion;

    invoke-static {p0}, Lcom/jmgo/setting/recovery/MemcSpeedItem;->self(Landroid/content/Context;)Landroid/content/Context;

    move-result-object v6

    invoke-virtual {v5, v6}, Lcom/jmgo/setting/data/video/AisrData$Companion;->getInstance(Landroid/content/Context;)Lcom/jmgo/setting/data/video/AisrData;

    move-result-object v5

    invoke-virtual {v5}, Lcom/jmgo/setting/base/BaseLiveData;->getData()Ljava/lang/Object;

    move-result-object v5

    check-cast v5, Lcom/jmgo/setting/data/video/AisrBean;

    if-eqz v5, :cond_6

    invoke-virtual {v5}, Lcom/jmgo/setting/data/video/AisrBean;->getAutoRate()Z

    move-result v5

    if-ne v5, v2, :cond_6

    const/4 v5, 0x1

    goto :goto_6

    :cond_6
    const/4 v5, 0x0

    :goto_6
    xor-int/2addr v5, v2

    .line 5
    sget-object v6, Lcom/jmgo/setting/data/signal/HdmiData;->Companion:Lcom/jmgo/setting/data/signal/HdmiData$Companion;

    invoke-static {p0}, Lcom/jmgo/setting/recovery/MemcSpeedItem;->self(Landroid/content/Context;)Landroid/content/Context;

    move-result-object v7

    invoke-virtual {v6, v7}, Lcom/jmgo/setting/data/signal/HdmiData$Companion;->getInstance(Landroid/content/Context;)Lcom/jmgo/setting/data/signal/HdmiData;

    move-result-object v7

    invoke-virtual {v7}, Lcom/jmgo/setting/base/BaseLiveData;->getData()Ljava/lang/Object;

    move-result-object v7

    check-cast v7, Lcom/jmgo/setting/data/signal/HdmiBean;

    if-eqz v7, :cond_7

    invoke-virtual {v7}, Lcom/jmgo/setting/data/signal/HdmiBean;->getCurrentSignal()Lcom/jmgo/systemlibrary/tv/ApiTVManager$SYS_TV_SOURCE;

    move-result-object v7

    goto :goto_7

    :cond_7
    move-object v7, v4

    :goto_7
    sget-object v8, Lcom/jmgo/systemlibrary/tv/ApiTVManager$SYS_TV_SOURCE;->HDMI:Lcom/jmgo/systemlibrary/tv/ApiTVManager$SYS_TV_SOURCE;

    if-eq v7, v8, :cond_a

    .line 6
    invoke-static {p0}, Lcom/jmgo/setting/recovery/MemcSpeedItem;->self(Landroid/content/Context;)Landroid/content/Context;

    move-result-object v7

    invoke-virtual {v6, v7}, Lcom/jmgo/setting/data/signal/HdmiData$Companion;->getInstance(Landroid/content/Context;)Lcom/jmgo/setting/data/signal/HdmiData;

    move-result-object v6

    invoke-virtual {v6}, Lcom/jmgo/setting/base/BaseLiveData;->getData()Ljava/lang/Object;

    move-result-object v6

    check-cast v6, Lcom/jmgo/setting/data/signal/HdmiBean;

    if-eqz v6, :cond_8

    invoke-virtual {v6}, Lcom/jmgo/setting/data/signal/HdmiBean;->getCurrentSignal()Lcom/jmgo/systemlibrary/tv/ApiTVManager$SYS_TV_SOURCE;

    move-result-object v4

    :cond_8
    sget-object v6, Lcom/jmgo/systemlibrary/tv/ApiTVManager$SYS_TV_SOURCE;->HDMI2:Lcom/jmgo/systemlibrary/tv/ApiTVManager$SYS_TV_SOURCE;

    if-ne v4, v6, :cond_9

    goto :goto_8

    :cond_9
    const/4 v4, 0x0

    goto :goto_9

    :cond_a
    :goto_8
    const/4 v4, 0x1

    .line 7
    :goto_9
    sget-object v6, Lcom/jmgo/setting/data/video/ThreeDData;->Companion:Lcom/jmgo/setting/data/video/ThreeDData$Companion;

    invoke-static {p0}, Lcom/jmgo/setting/recovery/MemcSpeedItem;->self(Landroid/content/Context;)Landroid/content/Context;

    move-result-object v7

    invoke-virtual {v6, v7}, Lcom/jmgo/setting/data/video/ThreeDData$Companion;->getInstance(Landroid/content/Context;)Lcom/jmgo/setting/data/video/ThreeDData;

    move-result-object v6

    invoke-virtual {v6}, Lcom/jmgo/setting/data/video/ThreeDData;->getThreeDBean()Lcom/jmgo/setting/data/video/ThreeDBean;

    move-result-object v6

    invoke-virtual {v6}, Lcom/jmgo/setting/data/video/ThreeDBean;->getThreeDimensionType()Lcom/jmgo/systemlibrary/tv/ApiTVManager$SYS_ENUM_3D_MODE;

    move-result-object v6

    sget-object v7, Lcom/jmgo/systemlibrary/tv/ApiTVManager$SYS_ENUM_3D_MODE;->NONE:Lcom/jmgo/systemlibrary/tv/ApiTVManager$SYS_ENUM_3D_MODE;

    if-ne v6, v7, :cond_b

    const/4 v6, 0x1

    goto :goto_a

    :cond_b
    const/4 v6, 0x0

    .line 8
    :goto_a
    new-instance v7, Ljava/lang/StringBuilder;

    invoke-direct {v7}, Ljava/lang/StringBuilder;-><init>()V

    const-string v8, "antiRainbowMoire = "

    invoke-virtual {v7, v8}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {v7, v0}, Ljava/lang/StringBuilder;->append(Z)Ljava/lang/StringBuilder;

    const-string v8, "   lowLatency = "

    invoke-virtual {v7, v8}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {v7, v3}, Ljava/lang/StringBuilder;->append(Z)Ljava/lang/StringBuilder;

    const-string v8, "   autoRate = "

    invoke-virtual {v7, v8}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {v7, v5}, Ljava/lang/StringBuilder;->append(Z)Ljava/lang/StringBuilder;

    const-string v8, "   threeDMode = "

    invoke-virtual {v7, v8}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {v7, v6}, Ljava/lang/StringBuilder;->append(Z)Ljava/lang/StringBuilder;

    invoke-virtual {v7}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v7

    const-string v8, "VideoPage"

    invoke-static {v8, v7}, Landroid/util/Log;->d(Ljava/lang/String;Ljava/lang/String;)I

    new-instance v7, Ljava/lang/StringBuilder;

    invoke-direct {v7}, Ljava/lang/StringBuilder;-><init>()V

    const-string v8, "extremeMemc: sourceIsHdmi1or2(blocks) = "

    invoke-virtual {v7, v8}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {v7, v4}, Ljava/lang/StringBuilder;->append(Z)Ljava/lang/StringBuilder;

    invoke-virtual {v7}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v7

    const-string v8, "VideoPage"

    invoke-static {v8, v7}, Landroid/util/Log;->d(Ljava/lang/String;Ljava/lang/String;)I

    if-eqz v0, :cond_c

    if-eqz v3, :cond_c

    if-eqz v5, :cond_c

    if-eqz v6, :cond_c

    if-nez v4, :cond_c

    const/4 v1, 0x1

    .line 9
    :cond_c
    sget-object v0, Lcom/jmgo/setting/recovery/MemcSpeedItem;->sItem:Lcom/jmgo/setting/widget/ConfigItem;

    if-nez v0, :cond_d

    goto :goto_b

    :cond_d
    invoke-virtual {v0, v1}, Lcom/jmgo/setting/widget/ConfigItem;->setFocusable(Z)V

    :goto_b
    return-void
.end method

.method public static add(Landroid/view/View;)V
    .locals 12

    invoke-static {}, Lcom/jmgo/setting/recovery/FwGate;->ok()Z

    move-result v0

    if-nez v0, :cond_go

    return-void

    :cond_go
    :try_start_0
    instance-of v0, p0, Landroid/widget/LinearLayout;

    if-eqz v0, :cond_end

    move-object v0, p0

    check-cast v0, Landroid/widget/LinearLayout;

    invoke-virtual {v0}, Landroid/widget/LinearLayout;->getContext()Landroid/content/Context;

    move-result-object v1

    invoke-virtual {v1}, Landroid/content/Context;->getResources()Landroid/content/res/Resources;

    move-result-object v2

    invoke-virtual {v1}, Landroid/content/Context;->getPackageName()Ljava/lang/String;

    move-result-object v3

    new-instance v4, Lcom/jmgo/setting/widget/ConfigItem;

    move-object v5, v1

    const/4 v6, 0x0

    const/4 v7, 0x0

    const/4 v8, 0x6

    const/4 v9, 0x0

    invoke-direct/range {v4 .. v9}, Lcom/jmgo/setting/widget/ConfigItem;-><init>(Landroid/content/Context;Landroid/util/AttributeSet;IILkotlin/jvm/internal/DefaultConstructorMarker;)V

    const-string v5, "extrme_speed_memc"

    const-string v6, "string"

    invoke-virtual {v2, v5, v6, v3}, Landroid/content/res/Resources;->getIdentifier(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)I

    move-result v5

    if-eqz v5, :cond_t0

    invoke-virtual {v2, v5}, Landroid/content/res/Resources;->getString(I)Ljava/lang/String;

    move-result-object v5

    goto :goto_t

    :cond_t0
    const-string v5, "Extreme Speed MEMC"

    :goto_t
    const-string v6, "toggle"

    new-instance v7, Lcom/jmgo/setting/recovery/MemcSpeedItem$Toggle;

    invoke-direct {v7, v1}, Lcom/jmgo/setting/recovery/MemcSpeedItem$Toggle;-><init>(Landroid/content/Context;)V

    invoke-virtual {v4, v6, v5, v7}, Lcom/jmgo/setting/widget/ConfigItem;->buildToggle(Ljava/lang/String;Ljava/lang/String;Lkotlin/jvm/functions/Function2;)Lcom/jmgo/setting/widget/ConfigItem;

    move-result-object v4

    invoke-static {v1}, Lcom/jmgo/setting/recovery/MemcSpeedItem;->readState(Landroid/content/Context;)Z

    move-result v5

    invoke-virtual {v4, v5}, Lcom/jmgo/setting/widget/ConfigItem;->setChecked(Z)V

    sput-object v4, Lcom/jmgo/setting/recovery/MemcSpeedItem;->sItem:Lcom/jmgo/setting/widget/ConfigItem;

    const-string v5, "toast_extrme_speed_memc"

    const-string v6, "string"

    invoke-virtual {v2, v5, v6, v3}, Landroid/content/res/Resources;->getIdentifier(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)I

    move-result v5

    if-eqz v5, :cond_p0

    invoke-static {v4, v5}, Lcom/jmgo/setting/widget/ConfigItemKt;->showPopString(Landroid/view/View;I)V

    :cond_p0
    invoke-static {v0, v4}, Lcom/jmgo/setting/utils/ViewExtKt;->addConfigItem(Landroid/widget/LinearLayout;Lcom/jmgo/setting/widget/ConfigItem;)V

    invoke-static {v1}, Lcom/jmgo/setting/recovery/MemcSpeedItem;->status(Landroid/content/Context;)V
    :try_end_0
    .catchall {:try_start_0 .. :try_end_0} :catchall_0

    :cond_end
    return-void

    :catchall_0
    move-exception v0

    const-string v1, "VideoPage"

    const-string v2, "extremeMemc: add failed"

    invoke-static {v1, v2, v0}, Landroid/util/Log;->w(Ljava/lang/String;Ljava/lang/String;Ljava/lang/Throwable;)I

    return-void
.end method

.method public static observe(Lcom/jmgo/setting/module/video/VideoPage;Landroidx/lifecycle/LifecycleOwner;)V
    .locals 4

    invoke-static {}, Lcom/jmgo/setting/recovery/FwGate;->ok()Z

    move-result v0

    if-nez v0, :cond_go

    return-void

    :cond_go
    :try_start_0
    invoke-virtual {p0}, Lcom/jmgo/setting/module/ModuleView;->getMContext()Landroid/content/Context;

    move-result-object v2

    new-instance v0, Lcom/jmgo/setting/recovery/MemcSpeedItem$Obs;

    invoke-direct {v0, v2}, Lcom/jmgo/setting/recovery/MemcSpeedItem$Obs;-><init>(Landroid/content/Context;)V

    sget-object v1, Lcom/jmgo/setting/data/video/PictureModeLivedata;->Companion:Lcom/jmgo/setting/data/video/PictureModeLivedata$Companion;

    invoke-virtual {v1, v2}, Lcom/jmgo/setting/data/video/PictureModeLivedata$Companion;->getInstance(Landroid/content/Context;)Lcom/jmgo/setting/data/video/PictureModeLivedata;

    move-result-object v1

    invoke-virtual {v1, p1, v0}, Landroidx/lifecycle/LiveData;->observe(Landroidx/lifecycle/LifecycleOwner;Landroidx/lifecycle/Observer;)V

    sget-object v1, Lcom/jmgo/setting/data/video/LowLatencyData;->Companion:Lcom/jmgo/setting/data/video/LowLatencyData$Companion;

    invoke-virtual {v1, v2}, Lcom/jmgo/setting/data/video/LowLatencyData$Companion;->getInstance(Landroid/content/Context;)Lcom/jmgo/setting/data/video/LowLatencyData;

    move-result-object v1

    invoke-virtual {v1, p1, v0}, Landroidx/lifecycle/LiveData;->observe(Landroidx/lifecycle/LifecycleOwner;Landroidx/lifecycle/Observer;)V

    sget-object v1, Lcom/jmgo/setting/data/video/AisrData;->Companion:Lcom/jmgo/setting/data/video/AisrData$Companion;

    invoke-virtual {v1, v2}, Lcom/jmgo/setting/data/video/AisrData$Companion;->getInstance(Landroid/content/Context;)Lcom/jmgo/setting/data/video/AisrData;

    move-result-object v1

    invoke-virtual {v1, p1, v0}, Landroidx/lifecycle/LiveData;->observe(Landroidx/lifecycle/LifecycleOwner;Landroidx/lifecycle/Observer;)V

    sget-object v1, Lcom/jmgo/setting/data/signal/HdmiData;->Companion:Lcom/jmgo/setting/data/signal/HdmiData$Companion;

    invoke-virtual {v1, v2}, Lcom/jmgo/setting/data/signal/HdmiData$Companion;->getInstance(Landroid/content/Context;)Lcom/jmgo/setting/data/signal/HdmiData;

    move-result-object v1

    invoke-virtual {v1, p1, v0}, Landroidx/lifecycle/LiveData;->observe(Landroidx/lifecycle/LifecycleOwner;Landroidx/lifecycle/Observer;)V

    sget-object v1, Lcom/jmgo/setting/data/video/ThreeDData;->Companion:Lcom/jmgo/setting/data/video/ThreeDData$Companion;

    invoke-virtual {v1, v2}, Lcom/jmgo/setting/data/video/ThreeDData$Companion;->getInstance(Landroid/content/Context;)Lcom/jmgo/setting/data/video/ThreeDData;

    move-result-object v1

    invoke-virtual {v1, p1, v0}, Landroidx/lifecycle/LiveData;->observe(Landroidx/lifecycle/LifecycleOwner;Landroidx/lifecycle/Observer;)V
    :try_end_0
    .catchall {:try_start_0 .. :try_end_0} :catchall_0

    return-void

    :catchall_0
    move-exception v0

    const-string v1, "VideoPage"

    const-string v2, "extremeMemc: observe failed"

    invoke-static {v1, v2, v0}, Landroid/util/Log;->w(Ljava/lang/String;Ljava/lang/String;Ljava/lang/Throwable;)I

    return-void
.end method

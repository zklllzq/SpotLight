const fs = require('fs');
const path = require('path');
const repoRoot = path.resolve(__dirname, '..', '..');
function repoFile(rel) { return path.join(repoRoot, rel); }

const debugPath = "M407.68 952L379.61 952L379.61 866.69L407.09 866.69Q418.40 866.69 427.42 871.81Q436.45 876.94 441.51 886.29Q446.58 895.63 446.64 907.23L446.64 907.23L446.64 911.16Q446.64 922.88 441.69 932.17Q436.74 941.45 427.74 946.70Q418.75 951.94 407.68 952L407.68 952ZM407.09 882.57L400.18 882.57L400.18 936.18L407.32 936.18Q416.17 936.18 420.92 929.88Q425.66 923.58 425.66 911.16L425.66 911.16L425.66 907.47Q425.66 895.11 420.92 888.84Q416.17 882.57 407.09 882.57L407.09 882.57ZM522.10 900.55L522.10 915.85L489.75 915.85L489.75 936.18L527.96 936.18L527.96 952L469.19 952L469.19 866.69L528.07 866.69L528.07 882.57L489.75 882.57L489.75 900.55L522.10 900.55ZM582.96 952L548.34 952L548.34 866.69L578.98 866.69Q595.45 866.69 604.03 872.72Q612.61 878.76 612.61 890.24L612.61 890.24Q612.61 896.86 609.57 901.55Q606.52 906.24 600.60 908.46L600.60 908.46Q607.28 910.22 610.86 915.03Q614.43 919.83 614.43 926.75L614.43 926.75Q614.43 939.29 606.49 945.58Q598.55 951.88 582.96 952L582.96 952ZM583.32 915.73L568.90 915.73L568.90 936.18L582.38 936.18Q587.95 936.18 590.93 933.63Q593.92 931.08 593.92 926.45L593.92 926.45Q593.92 915.79 583.32 915.73L583.32 915.73ZM568.90 882.57L568.90 902.25L579.63 902.25Q586.36 902.20 589.23 899.79Q592.11 897.39 592.11 892.70L592.11 892.70Q592.11 887.31 589 884.94Q585.89 882.57 578.98 882.57L578.98 882.57L568.90 882.57ZM684.09 866.69L704.65 866.69L704.65 922.53Q704.65 932.02 700.61 938.96Q696.57 945.91 689.01 949.54Q681.45 953.17 671.14 953.17L671.14 953.17Q655.55 953.17 646.59 945.09Q637.62 937 637.45 922.94L637.45 922.94L637.45 866.69L658.13 866.69L658.13 923.35Q658.48 937.35 671.14 937.35L671.14 937.35Q677.52 937.35 680.80 933.84Q684.09 930.32 684.09 922.41L684.09 922.41L684.09 866.69ZM799.33 906.41L799.33 941.45Q794.58 946.73 785.44 949.95Q776.30 953.17 765.40 953.17L765.40 953.17Q748.64 953.17 738.63 942.92Q728.61 932.66 727.90 914.38L727.90 914.38L727.84 907Q727.84 894.40 732.30 885.00Q736.75 875.59 745.04 870.53Q753.33 865.46 764.23 865.46L764.23 865.46Q780.17 865.46 788.99 872.75Q797.80 880.05 799.27 894.52L799.27 894.52L779.46 894.52Q778.41 887.37 774.89 884.32Q771.38 881.28 764.93 881.28L764.93 881.28Q757.20 881.28 752.98 887.84Q748.76 894.40 748.70 906.59L748.70 906.59L748.70 911.75Q748.70 924.52 753.07 930.94Q757.43 937.35 766.81 937.35L766.81 937.35Q774.84 937.35 778.76 933.78L778.76 933.78L778.76 920.54L764.46 920.54L764.46 906.41L799.33 906.41Z";

const debugLightXml = `<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="1536"
    android:viewportHeight="1536">
    
    <!-- 全局背景填充，作为安全出血区 -->
    <path android:pathData="M0,0 h1536 v1536 h-1536 Z">
        <aapt:attr name="android:fillColor">
            <gradient android:type="linear" android:startX="0" android:startY="0" android:endX="1536" android:endY="1536">
                <item android:offset="0" android:color="#FF165DFF"/>
                <item android:offset="1" android:color="#FF0E42D2"/>
            </gradient>
        </aapt:attr>
    </path>

    <group android:translateX="256" android:translateY="256">
        <path android:pathData="M228,0 L796,0 Q1024,0 1024,228 L1024,796 Q1024,1024 796,1024 L228,1024 Q0,1024 0,796 L0,228 Q0,0 228,0 Z">
            <aapt:attr name="android:fillColor">
                <gradient android:type="linear" android:startX="0" android:startY="0" android:endX="1024" android:endY="1024">
                    <item android:offset="0" android:color="#FF165DFF"/>
                    <item android:offset="1" android:color="#FF0E42D2"/>
                </gradient>
            </aapt:attr>
        </path>
        
        <path android:pathData="M512,300 m-400,0 a400,400 0 1,1 800,0 a400,400 0 1,1 -800,0">
            <aapt:attr name="android:fillColor">
                <gradient android:type="radial" android:centerX="512" android:centerY="300" android:gradientRadius="400">
                    <item android:offset="0" android:color="#66FFFFFF"/>
                    <item android:offset="0.7" android:color="#1AFFFFFF"/>
                    <item android:offset="1" android:color="#00FFFFFF"/>
                </gradient>
            </aapt:attr>
        </path>
        
        <path android:pathData="M412,200 L612,200 L660,550 L364,550 Z" android:fillAlpha="0.6">
            <aapt:attr name="android:fillColor">
                <gradient android:type="linear" android:startX="512" android:startY="200" android:endX="512" android:endY="600">
                    <item android:offset="0" android:color="#F2FFFFFF"/>
                    <item android:offset="1" android:color="#4DFFFFFF"/>
                </gradient>
            </aapt:attr>
        </path>
        
        <path android:pathData="M392,200 a120,40 0 1,1 240,0 a120,40 0 1,1 -240,0" android:fillColor="#E6FFFFFF"/>
        <path android:pathData="M412,195 a100,30 0 1,1 200,0 a100,30 0 1,1 -200,0" android:fillColor="#FFF0F7FF"/>
        <path android:pathData="M452,200 a60,60 0 1,1 120,0 a60,60 0 1,1 -120,0" android:fillColor="#FFFFFFFF"/>
        <path android:pathData="M467,200 a45,45 0 1,1 90,0 a45,45 0 1,1 -90,0" android:fillColor="#FFFFF8E1"/>
        <path android:pathData="M487,200 a25,25 0 1,1 50,0 a25,25 0 1,1 -50,0" android:fillColor="#FFFFD54F"/>
        
        <group android:alpha="0.95">
            <path android:pathData="M304,420 L720,420 Q744,420 744,444 L744,656 Q744,680 720,680 L304,680 Q280,680 280,656 L280,444 Q280,420 304,420 Z" android:fillColor="#FFFFFFFF"/>
            <path android:pathData="M334,460 L586,460 A14,14 0 0,1 586,488 L334,488 A14,14 0 0,1 334,460 Z" android:fillColor="#FF165DFF"/>
            <path android:pathData="M334,460 L526,460 A14,14 0 0,1 526,488 L334,488 A14,14 0 0,1 334,460 Z" android:fillColor="#4080FF" android:fillAlpha="0.3"/>
            <path android:pathData="M328,515 L696,515 A8,8 0 0,1 696,531 L328,531 A8,8 0 0,1 328,515 Z" android:fillColor="#4080FF" android:fillAlpha="0.5"/>
            <path android:pathData="M328,550 L662,550 A8,8 0 0,1 662,566 L328,566 A8,8 0 0,1 328,550 Z" android:fillColor="#4080FF" android:fillAlpha="0.5"/>
            <path android:pathData="M328,585 L632,585 A8,8 0 0,1 632,601 L328,601 A8,8 0 0,1 328,585 Z" android:fillColor="#4080FF" android:fillAlpha="0.5"/>
            <path android:pathData="M312,645 a18,18 0 1,1 36,0 a18,18 0 1,1 -36,0" android:fillColor="#FF165DFF"/>
            <path android:pathData="M319,645 a11,11 0 1,1 22,0 a11,11 0 1,1 -22,0" android:fillColor="#FFFFFFFF"/>
            <path android:pathData="M389,631 L451,631 A14,14 0 0,1 451,659 L389,659 A14,14 0 0,1 389,631 Z" android:fillColor="#FFF0F7FF"/>
            <path android:pathData="M393,645 a7,7 0 1,1 14,0 a7,7 0 1,1 -14,0" android:fillColor="#FF4080FF"/>
        </group>
        
        <path android:pathData="M180,320 a20,20 0 1,1 40,0 a20,20 0 1,1 -40,0" android:fillColor="#99FFFFFF"/>
        <path android:pathData="M804,360 a16,16 0 1,1 32,0 a16,16 0 1,1 -32,0" android:fillColor="#80FFFFFF"/>
        <path android:pathData="M748,250 a12,12 0 1,1 24,0 a12,12 0 1,1 -24,0" android:fillColor="#B3FFFFFF"/>
        
        <group>
            <clip-path android:pathData="M228,0 L796,0 Q1024,0 1024,228 L1024,796 Q1024,1024 796,1024 L228,1024 Q0,1024 0,796 L0,228 Q0,0 228,0 Z" />
            
            <path android:pathData="M0,796 L1024,796 L1024,1024 L0,1024 Z">
                <aapt:attr name="android:fillColor">
                    <gradient android:type="linear" android:startX="0" android:startY="796" android:endX="1024" android:endY="796">
                        <item android:offset="0" android:color="#FFFF6B35"/>
                        <item android:offset="0.5" android:color="#FFF7931E"/>
                        <item android:offset="1" android:color="#FFFF6B35"/>
                    </gradient>
                </aapt:attr>
            </path>
            <path android:pathData="M0,796 L1024,796 L1024,802 L0,802 Z" android:fillColor="#4DFFFFFF"/>
            <path android:pathData="M0,802 L1024,802 L1024,804 L0,804 Z" android:fillColor="#26000000"/>
            
            <group android:translateX="255" android:translateY="916" android:scaleX="1.4" android:scaleY="1.4">
                <path android:pathData="M-45,0 a45,45 0 1,1 90,0 a45,45 0 1,1 -90,0" android:fillColor="#40FFFFFF"/>
                <path android:pathData="M-38,0 a38,38 0 1,1 76,0 a38,38 0 1,1 -76,0" android:fillColor="#F2FFFFFF"/>
                <path android:pathData="M-20,3 a20,26 0 1,1 40,0 a20,26 0 1,1 -40,0" android:fillColor="#FFFF6B35"/>
                <path android:pathData="M-14,-12 a14,14 0 1,1 28,0 a14,14 0 1,1 -28,0" android:fillColor="#FFFF6B35"/>
                <path android:pathData="M-10,-14 a4,4 0 1,1 8,0 a4,4 0 1,1 -8,0" android:fillColor="#FFFFFFFF"/>
                <path android:pathData="M2,-14 a4,4 0 1,1 8,0 a4,4 0 1,1 -8,0" android:fillColor="#FFFFFFFF"/>
                <path android:pathData="M-8,-14 a2,2 0 1,1 4,0 a2,2 0 1,1 -4,0" android:fillColor="#FF000000"/>
                <path android:pathData="M4,-14 a2,2 0 1,1 4,0 a2,2 0 1,1 -4,0" android:fillColor="#FF000000"/>
                <path android:pathData="M-10,-20 Q-16,-28 -20,-36" android:strokeColor="#FFFF6B35" android:strokeWidth="4" android:strokeLineCap="round"/>
                <path android:pathData="M10,-20 Q16,-28 20,-36" android:strokeColor="#FFFF6B35" android:strokeWidth="4" android:strokeLineCap="round"/>
                <path android:pathData="M-25,-36 a5,5 0 1,1 10,0 a5,5 0 1,1 -10,0" android:fillColor="#FFFF6B35"/>
                <path android:pathData="M15,-36 a5,5 0 1,1 10,0 a5,5 0 1,1 -10,0" android:fillColor="#FFFF6B35"/>
            </group>
            
            <path android:pathData="M162,890 a8,8 0 1,1 16,0 a8,8 0 1,1 -16,0" android:fillColor="#99FFFFFF"/>
            <path android:pathData="M204,930 a6,6 0 1,1 12,0 a6,6 0 1,1 -12,0" android:fillColor="#80FFFFFF"/>
            <path android:pathData="M872,890 a8,8 0 1,1 16,0 a8,8 0 1,1 -16,0" android:fillColor="#99FFFFFF"/>
            <path android:pathData="M834,930 a6,6 0 1,1 12,0 a6,6 0 1,1 -12,0" android:fillColor="#80FFFFFF"/>
            
            <path android:pathData="${debugPath}" android:fillColor="#FFFFFFFF"/>
        </group>
    </group>
</vector>`;

fs.writeFileSync(repoFile('app/src/debug/res/drawable/ic_launcher_foreground.xml'), debugLightXml);

const debugDarkXml = `<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="1536"
    android:viewportHeight="1536">
    
    <path android:pathData="M0,0 h1536 v1536 h-1536 Z">
        <aapt:attr name="android:fillColor">
            <gradient android:type="linear" android:startX="0" android:startY="0" android:endX="1536" android:endY="1536">
                <item android:offset="0" android:color="#FF0A0E1A"/>
                <item android:offset="1" android:color="#FF141E38"/>
            </gradient>
        </aapt:attr>
    </path>

    <group android:translateX="256" android:translateY="256">
        <path android:pathData="M228,0 L796,0 Q1024,0 1024,228 L1024,796 Q1024,1024 796,1024 L228,1024 Q0,1024 0,796 L0,228 Q0,0 228,0 Z">
            <aapt:attr name="android:fillColor">
                <gradient android:type="linear" android:startX="0" android:startY="0" android:endX="1024" android:endY="1024">
                    <item android:offset="0" android:color="#FF0A0E1A"/>
                    <item android:offset="1" android:color="#FF141E38"/>
                </gradient>
            </aapt:attr>
        </path>
        
        <path android:pathData="M228,4 L796,4 Q1020,4 1020,228 L1020,796 Q1020,1020 796,1020 L228,1020 Q4,1020 4,796 L4,228 Q4,4 228,4 Z" android:strokeColor="#FF609FFF" android:strokeWidth="2" android:strokeAlpha="0.3"/>
        
        <path android:pathData="M512,300 m-400,0 a400,400 0 1,1 800,0 a400,400 0 1,1 -800,0">
            <aapt:attr name="android:fillColor">
                <gradient android:type="radial" android:centerX="512" android:centerY="300" android:gradientRadius="400">
                    <item android:offset="0" android:color="#80609FFF"/>
                    <item android:offset="0.5" android:color="#33337EFF"/>
                    <item android:offset="1" android:color="#00337EFF"/>
                </gradient>
            </aapt:attr>
        </path>
        
        <path android:pathData="M412,200 L612,200 L660,550 L364,550 Z" android:fillAlpha="0.8">
            <aapt:attr name="android:fillColor">
                <gradient android:type="linear" android:startX="512" android:startY="200" android:endX="512" android:endY="600">
                    <item android:offset="0" android:color="#E6609FFF"/>
                    <item android:offset="0.5" android:color="#99337EFF"/>
                    <item android:offset="1" android:color="#331E63E0"/>
                </gradient>
            </aapt:attr>
        </path>
        
        <path android:pathData="M392,200 a120,40 0 1,1 240,0 a120,40 0 1,1 -240,0" android:fillColor="#CC609FFF"/>
        <path android:pathData="M412,195 a100,30 0 1,1 200,0 a100,30 0 1,1 -200,0" android:fillColor="#997AB2FF"/>
        
        <path android:pathData="M452,200 a60,60 0 1,1 120,0 a60,60 0 1,1 -120,0">
            <aapt:attr name="android:fillColor">
                <gradient android:type="radial" android:centerX="512" android:centerY="200" android:gradientRadius="60">
                    <item android:offset="0" android:color="#FFFFFFFF"/>
                    <item android:offset="0.4" android:color="#FF609FFF"/>
                    <item android:offset="1" android:color="#FF337EFF"/>
                </gradient>
            </aapt:attr>
        </path>
        <path android:pathData="M467,200 a45,45 0 1,1 90,0 a45,45 0 1,1 -90,0" android:fillColor="#E6FFFFFF"/>
        <path android:pathData="M487,200 a25,25 0 1,1 50,0 a25,25 0 1,1 -50,0" android:fillColor="#FFFFFFFF"/>
        
        <path android:pathData="M442,200 a70,70 0 1,1 140,0 a70,70 0 1,1 -140,0" android:strokeColor="#FF609FFF" android:strokeWidth="3" android:strokeAlpha="0.6"/>
        <path android:pathData="M427,200 a85,85 0 1,1 170,0 a85,85 0 1,1 -170,0" android:strokeColor="#FF609FFF" android:strokeWidth="2" android:strokeAlpha="0.3"/>
        
        <group>
            <path android:pathData="M304,420 L720,420 Q744,420 744,444 L744,656 Q744,680 720,680 L304,680 Q280,680 280,656 L280,444 Q280,420 304,420 Z" android:fillColor="#FFE3F2FF" android:fillAlpha="0.95"/>
            <path android:pathData="M304,420 L720,420 Q744,420 744,444 L744,656 Q744,680 720,680 L304,680 Q280,680 280,656 L280,444 Q280,420 304,420 Z" android:strokeColor="#FF609FFF" android:strokeWidth="2" android:strokeAlpha="0.4"/>
            
            <path android:pathData="M334,460 L586,460 A14,14 0 0,1 586,488 L334,488 A14,14 0 0,1 334,460 Z" android:fillColor="#FF165DFF"/>
            <path android:pathData="M334,460 L526,460 A14,14 0 0,1 526,488 L334,488 A14,14 0 0,1 334,460 Z" android:fillColor="#FF0E42D2" android:fillAlpha="0.4"/>
            <path android:pathData="M328,515 L696,515 A8,8 0 0,1 696,531 L328,531 A8,8 0 0,1 328,515 Z" android:fillColor="#FF4080FF" android:fillAlpha="0.7"/>
            <path android:pathData="M328,550 L662,550 A8,8 0 0,1 662,566 L328,566 A8,8 0 0,1 328,550 Z" android:fillColor="#FF4080FF" android:fillAlpha="0.7"/>
            <path android:pathData="M328,585 L632,585 A8,8 0 0,1 632,601 L328,601 A8,8 0 0,1 328,585 Z" android:fillColor="#FF4080FF" android:fillAlpha="0.7"/>
            
            <path android:pathData="M312,645 a18,18 0 1,1 36,0 a18,18 0 1,1 -36,0" android:fillColor="#FF165DFF"/>
            <path android:pathData="M319,645 a11,11 0 1,1 22,0 a11,11 0 1,1 -22,0" android:fillColor="#FFFFFFFF"/>
            <path android:pathData="M389,631 L451,631 A14,14 0 0,1 451,659 L389,659 A14,14 0 0,1 389,631 Z" android:fillColor="#FF337EFF" android:fillAlpha="0.3"/>
            <path android:pathData="M393,645 a7,7 0 1,1 14,0 a7,7 0 1,1 -14,0" android:fillColor="#FF165DFF"/>
        </group>
        
        <path android:pathData="M180,320 a20,20 0 1,1 40,0 a20,20 0 1,1 -40,0" android:fillColor="#CC609FFF"/>
        <path android:pathData="M188,320 a12,12 0 1,1 24,0 a12,12 0 1,1 -24,0" android:fillColor="#99FFFFFF"/>
        <path android:pathData="M804,360 a16,16 0 1,1 32,0 a16,16 0 1,1 -32,0" android:fillColor="#B3609FFF"/>
        <path android:pathData="M810,360 a10,10 0 1,1 20,0 a10,10 0 1,1 -20,0" android:fillColor="#80FFFFFF"/>
        <path android:pathData="M748,250 a12,12 0 1,1 24,0 a12,12 0 1,1 -24,0" android:fillColor="#CC609FFF"/>
        <path android:pathData="M754,250 a6,6 0 1,1 12,0 a6,6 0 1,1 -12,0" android:fillColor="#B3FFFFFF"/>
        
        <group>
            <clip-path android:pathData="M228,0 L796,0 Q1024,0 1024,228 L1024,796 Q1024,1024 796,1024 L228,1024 Q0,1024 0,796 L0,228 Q0,0 228,0 Z" />
            
            <path android:pathData="M0,796 L1024,796 L1024,1024 L0,1024 Z">
                <aapt:attr name="android:fillColor">
                    <gradient android:type="linear" android:startX="0" android:startY="796" android:endX="1024" android:endY="796">
                        <item android:offset="0" android:color="#FFFF8C42"/>
                        <item android:offset="0.5" android:color="#FFFFB74D"/>
                        <item android:offset="1" android:color="#FFFF8C42"/>
                    </gradient>
                </aapt:attr>
            </path>
            
            <path android:pathData="M0,790 L1024,790 L1024,798 L0,798 Z" android:fillColor="#99FFD54F"/>
            <path android:pathData="M0,796 L1024,796 L1024,800 L0,800 Z" android:fillColor="#66FFFFFF"/>
            
            <group android:translateX="255" android:translateY="916" android:scaleX="1.4" android:scaleY="1.4">
                <path android:pathData="M-48,0 a48,48 0 1,1 96,0 a48,48 0 1,1 -96,0" android:fillColor="#4DFFD54F"/>
                <path android:pathData="M-45,0 a45,45 0 1,1 90,0 a45,45 0 1,1 -90,0" android:fillColor="#33FFFFFF"/>
                <path android:pathData="M-38,0 a38,38 0 1,1 76,0 a38,38 0 1,1 -76,0" android:fillColor="#FAFFFFFF"/>
                <path android:pathData="M-20,3 a20,26 0 1,1 40,0 a20,26 0 1,1 -40,0" android:fillColor="#FFFF6B35"/>
                <path android:pathData="M-14,-12 a14,14 0 1,1 28,0 a14,14 0 1,1 -28,0" android:fillColor="#FFFF6B35"/>
                <path android:pathData="M-10,-14 a4,4 0 1,1 8,0 a4,4 0 1,1 -8,0" android:fillColor="#FFFFFFFF"/>
                <path android:pathData="M2,-14 a4,4 0 1,1 8,0 a4,4 0 1,1 -8,0" android:fillColor="#FFFFFFFF"/>
                <path android:pathData="M-8,-14 a2,2 0 1,1 4,0 a2,2 0 1,1 -4,0" android:fillColor="#FF000000"/>
                <path android:pathData="M4,-14 a2,2 0 1,1 4,0 a2,2 0 1,1 -4,0" android:fillColor="#FF000000"/>
                <path android:pathData="M-10,-20 Q-16,-28 -20,-36" android:strokeColor="#FFFF6B35" android:strokeWidth="4" android:strokeLineCap="round"/>
                <path android:pathData="M10,-20 Q16,-28 20,-36" android:strokeColor="#FFFF6B35" android:strokeWidth="4" android:strokeLineCap="round"/>
                <path android:pathData="M-25,-36 a5,5 0 1,1 10,0 a5,5 0 1,1 -10,0" android:fillColor="#FFFF6B35"/>
                <path android:pathData="M15,-36 a5,5 0 1,1 10,0 a5,5 0 1,1 -10,0" android:fillColor="#FFFF6B35"/>
            </group>
            
            <path android:pathData="M160,890 a10,10 0 1,1 20,0 a10,10 0 1,1 -20,0" android:fillColor="#CCFFFFFF"/>
            <path android:pathData="M202,930 a8,8 0 1,1 16,0 a8,8 0 1,1 -16,0" android:fillColor="#B3FFFFFF"/>
            <path android:pathData="M870,890 a10,10 0 1,1 20,0 a10,10 0 1,1 -20,0" android:fillColor="#CCFFFFFF"/>
            <path android:pathData="M832,930 a8,8 0 1,1 16,0 a8,8 0 1,1 -16,0" android:fillColor="#B3FFFFFF"/>
            
            <path android:pathData="M264,880 a6,6 0 1,1 12,0 a6,6 0 1,1 -12,0" android:fillColor="#99FFD54F"/>
            <path android:pathData="M758,880 a6,6 0 1,1 12,0 a6,6 0 1,1 -12,0" android:fillColor="#99FFD54F"/>
            
            <path android:pathData="${debugPath}" android:fillColor="#FFFFFFFF"/>
        </group>
    </group>
</vector>`;

fs.writeFileSync(repoFile('app/src/debug/res/drawable-night/ic_launcher_foreground.xml'), debugDarkXml);

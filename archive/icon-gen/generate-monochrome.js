const fs = require('fs');
const path = require('path');
const repoRoot = path.resolve(__dirname, '..', '..');
function repoFile(rel) { return path.join(repoRoot, rel); }

const releaseMonochrome = `<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="1024"
    android:viewportHeight="1024">
    <!-- Spotlight beam -->
    <path android:pathData="M412,200 L612,200 L680,650 L344,650 Z" android:fillColor="#000000" android:fillAlpha="0.15"/>
    
    <!-- Top ellipse -->
    <path android:pathData="M392,200 a120,40 0 1,1 240,0 a120,40 0 1,1 -240,0" android:fillColor="#000000" android:fillAlpha="0.3"/>
    <path android:pathData="M412,195 a100,30 0 1,1 200,0 a100,30 0 1,1 -200,0" android:fillColor="#000000" android:fillAlpha="0.15"/>
    
    <path android:pathData="M452,200 a60,60 0 1,1 120,0 a60,60 0 1,1 -120,0" android:fillColor="#000000" android:fillAlpha="0.5"/>
    <path android:pathData="M467,200 a45,45 0 1,1 90,0 a45,45 0 1,1 -90,0" android:fillColor="#000000" android:fillAlpha="0.8"/>
    <path android:pathData="M487,200 a25,25 0 1,1 50,0 a25,25 0 1,1 -50,0" android:fillColor="#000000" android:fillAlpha="1.0"/>
    
    <!-- Card Background (solid white originally) -> outline + light fill -->
    <path android:pathData="M320,544 Q320,520 344,520 L680,520 Q704,520 704,544 L704,776 Q704,800 680,800 L344,800 Q320,800 320,776 Z" 
          android:strokeColor="#000000" android:strokeWidth="16" android:fillColor="#000000" android:fillAlpha="0.05"/>
          
    <path android:pathData="M360,560 L600,560 L600,584 L360,584 Z" android:fillColor="#000000" android:fillAlpha="0.9"/>
    
    <path android:pathData="M360,610 L664,610 L664,624 L360,624 Z" android:fillColor="#000000" android:fillAlpha="0.5"/>
    <path android:pathData="M360,640 L640,640 L640,654 L360,654 Z" android:fillColor="#000000" android:fillAlpha="0.5"/>
    <path android:pathData="M360,670 L620,670 L620,684 L360,684 Z" android:fillColor="#000000" android:fillAlpha="0.5"/>
    
    <path android:pathData="M354,734 A16,16 0 1,1 385.99,734 A16,16 0 1,1 354,734" android:fillColor="#000000" android:fillAlpha="0.9"/>
    
    <path android:pathData="M410,738 L490,738 L490,762 L410,762 Z" android:fillColor="#000000" android:fillAlpha="0.2"/>
    <path android:pathData="M424,744 A6,6 0 1,1 435.99,744 A6,6 0 1,1 424,744" android:fillColor="#000000" android:fillAlpha="0.7"/>
    
    <!-- Stars -->
    <path android:pathData="M260,360 A20,20 0 1,1 299.99,360 A20,20 0 1,1 260,360" android:fillColor="#000000" android:fillAlpha="0.4"/>
    <path android:pathData="M724,404 A16,16 0 1,1 755.99,404 A16,16 0 1,1 724,404" android:fillColor="#000000" android:fillAlpha="0.3"/>
    <path android:pathData="M668,288 A12,12 0 1,1 691.99,288 A12,12 0 1,1 668,288" android:fillColor="#000000" android:fillAlpha="0.5"/>
</vector>`;

fs.writeFileSync(repoFile('app/src/main/res/drawable/ic_launcher_monochrome.xml'), releaseMonochrome);
console.log('Wrote main monochrome icon.');

const debugPath = "M629.51 998.61L601.45 998.61L601.45 913.30L628.93 913.30Q640.23 913.30 649.26 918.43Q658.28 923.55 663.35 932.90Q668.42 942.24 668.48 953.85L668.48 953.85L668.48 957.77Q668.48 969.49 663.53 978.78Q658.57 988.06 649.58 993.31Q640.59 998.55 629.51 998.61L629.51 998.61ZM628.93 929.18L622.01 929.18L622.01 982.79L629.16 982.79Q638.01 982.79 642.75 976.49Q647.50 970.19 647.50 957.77L647.50 957.77L647.50 954.08Q647.50 941.72 642.75 935.45Q638.01 929.18 628.93 929.18L628.93 929.18ZM743.93 947.17L743.93 962.46L711.59 962.46L711.59 982.79L749.79 982.79L749.79 998.61L691.02 998.61L691.02 913.30L749.91 913.30L749.91 929.18L711.59 929.18L711.59 947.17L743.93 947.17ZM804.80 998.61L770.17 998.61L770.17 913.30L800.82 913.30Q817.28 913.30 825.87 919.33Q834.45 925.37 834.45 936.85L834.45 936.85Q834.45 943.47 831.40 948.16Q828.36 952.85 822.44 955.08L822.44 955.08Q829.12 956.83 832.69 961.64Q836.27 966.44 836.27 973.36L836.27 973.36Q836.27 985.90 828.33 992.20Q820.39 998.49 804.80 998.61L804.80 998.61ZM805.15 962.34L790.74 962.34L790.74 982.79L804.21 982.79Q809.78 982.79 812.77 980.24Q815.76 977.69 815.76 973.06L815.76 973.06Q815.76 962.40 805.15 962.34L805.15 962.34ZM790.74 929.18L790.74 948.87L801.46 948.87Q808.20 948.81 811.07 946.40Q813.94 944.00 813.94 939.31L813.94 939.31Q813.94 933.92 810.84 931.55Q807.73 929.18 800.82 929.18L800.82 929.18L790.74 929.18ZM905.92 913.30L926.49 913.30L926.49 969.14Q926.49 978.63 922.45 985.57Q918.40 992.52 910.84 996.15Q903.29 999.78 892.97 999.78L892.97 999.78Q877.39 999.78 868.42 991.70Q859.46 983.61 859.28 969.55L859.28 969.55L859.28 913.30L879.96 913.30L879.96 969.96Q880.32 983.96 892.97 983.96L892.97 983.96Q899.36 983.96 902.64 980.45Q905.92 976.93 905.92 969.02L905.92 969.02L905.92 913.30ZM1021.16 953.03L1021.16 988.06Q1016.42 993.34 1007.28 996.56Q998.14 999.78 987.24 999.78L987.24 999.78Q970.48 999.78 960.46 989.53Q950.44 979.28 949.74 960.99L949.74 960.99L949.68 953.61Q949.68 941.01 954.13 931.61Q958.59 922.21 966.88 917.14Q975.17 912.07 986.07 912.07L986.07 912.07Q1002.00 912.07 1010.82 919.36Q1019.64 926.66 1021.11 941.13L1021.11 941.13L1001.30 941.13Q1000.25 933.98 996.73 930.94Q993.21 927.89 986.77 927.89L986.77 927.89Q979.04 927.89 974.82 934.45Q970.60 941.01 970.54 953.20L970.54 953.20L970.54 958.36Q970.54 971.13 974.90 977.55Q979.27 983.96 988.64 983.96L988.64 983.96Q996.67 983.96 1000.60 980.39L1000.60 980.39L1000.60 967.15L986.30 967.15L986.30 953.03L1021.16 953.03Z";

const debugMonochrome = `<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="1024"
    android:viewportHeight="1024">
    <!-- Spotlight beam -->
    <path android:pathData="M412,200 L612,200 L660,550 L364,550 Z" android:fillColor="#000000" android:fillAlpha="0.15"/>
    
    <!-- Top ellipse -->
    <path android:pathData="M392,200 a120,40 0 1,1 240,0 a120,40 0 1,1 -240,0" android:fillColor="#000000" android:fillAlpha="0.3"/>
    
    <path android:pathData="M452,200 a60,60 0 1,1 120,0 a60,60 0 1,1 -120,0" android:fillColor="#000000" android:fillAlpha="0.5"/>
    <path android:pathData="M467,200 a45,45 0 1,1 90,0 a45,45 0 1,1 -90,0" android:fillColor="#000000" android:fillAlpha="0.8"/>
    
    <!-- Card Background (solid white originally) -> outline + light fill -->
    <path android:pathData="M304,420 L720,420 Q744,420 744,444 L744,656 Q744,680 720,680 L304,680 Q280,680 280,656 L280,444 Q280,420 304,420 Z" 
          android:strokeColor="#000000" android:strokeWidth="16" android:fillColor="#000000" android:fillAlpha="0.05"/>
          
    <path android:pathData="M334,460 L586,460 A14,14 0 0,1 586,488 L334,488 A14,14 0 0,1 334,460 Z" android:fillColor="#000000" android:fillAlpha="0.9"/>
    
    <path android:pathData="M328,515 L696,515 A8,8 0 0,1 696,531 L328,531 A8,8 0 0,1 328,515 Z" android:fillColor="#000000" android:fillAlpha="0.5"/>
    <path android:pathData="M328,550 L662,550 A8,8 0 0,1 662,566 L328,566 A8,8 0 0,1 328,550 Z" android:fillColor="#000000" android:fillAlpha="0.5"/>
    <path android:pathData="M328,585 L632,585 A8,8 0 0,1 632,601 L328,601 A8,8 0 0,1 328,585 Z" android:fillColor="#000000" android:fillAlpha="0.5"/>
    
    <path android:pathData="M312,645 a18,18 0 1,1 36,0 a18,18 0 1,1 -36,0" android:fillColor="#000000" android:fillAlpha="0.9"/>
    
    <!-- Stars -->
    <path android:pathData="M180,320 a20,20 0 1,1 40,0 a20,20 0 1,1 -40,0" android:fillColor="#000000" android:fillAlpha="0.4"/>
    <path android:pathData="M804,360 a16,16 0 1,1 32,0 a16,16 0 1,1 -32,0" android:fillColor="#000000" android:fillAlpha="0.3"/>
    
    <!-- Banner with ClipPath -->
    <group>
        <clip-path android:pathData="M228,0 L796,0 Q1024,0 1024,228 L1024,796 Q1024,1024 796,1024 L228,1024 Q0,1024 0,796 L0,228 Q0,0 228,0 Z" />
        
        <path android:pathData="M0,796 L1024,796 L1024,1024 L0,1024 Z" android:fillColor="#000000" android:fillAlpha="0.2"/>
        
        <group android:translateX="255" android:translateY="916" android:scaleX="1.4" android:scaleY="1.4">
            <path android:pathData="M-38,0 a38,38 0 1,1 76,0 a38,38 0 1,1 -76,0" android:fillColor="#000000" android:fillAlpha="0.8"/>
            <path android:pathData="M-20,3 a20,26 0 1,1 40,0 a20,26 0 1,1 -40,0" android:fillColor="#000000" android:fillAlpha="0.3"/>
            <path android:pathData="M-14,-12 a14,14 0 1,1 28,0 a14,14 0 1,1 -28,0" android:fillColor="#000000" android:fillAlpha="0.3"/>
            <path android:pathData="M-10,-20 Q-16,-28 -20,-36" android:strokeColor="#000000" android:strokeWidth="4" android:strokeLineCap="round" android:strokeAlpha="0.5"/>
            <path android:pathData="M10,-20 Q16,-28 20,-36" android:strokeColor="#000000" android:strokeWidth="4" android:strokeLineCap="round" android:strokeAlpha="0.5"/>
            <path android:pathData="M-25,-36 a5,5 0 1,1 10,0 a5,5 0 1,1 -10,0" android:fillColor="#000000" android:fillAlpha="0.5"/>
            <path android:pathData="M15,-36 a5,5 0 1,1 10,0 a5,5 0 1,1 -10,0" android:fillColor="#000000" android:fillAlpha="0.5"/>
        </group>
        
        <path android:pathData="${debugPath}" android:fillColor="#000000" android:fillAlpha="0.9"/>
    </group>
</vector>`;

if (!fs.existsSync(repoFile('app/src/debug/res/drawable'))) fs.mkdirSync(repoFile('app/src/debug/res/drawable'), { recursive: true });
fs.writeFileSync(repoFile('app/src/debug/res/drawable/ic_launcher_monochrome.xml'), debugMonochrome);
console.log('Wrote debug monochrome icon.');

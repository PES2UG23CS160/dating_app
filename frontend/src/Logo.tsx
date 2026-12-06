import {useId} from 'react';

/** Folded ribbon U-heart mark matching the Unfold brand identity. */
export function UnfoldMark({
 size=26,
 tone='brand',
 className='',
 spin=false
}:{
 size?:number;
 tone?:'brand'|'light'|'mono';
 className?:string;
 spin?:boolean;
}){
 const uid=useId().replace(/:/g,'');
 const leftId=`uf-l-${uid}`;
 const rightId=`uf-r-${uid}`;
 const shadowId=`uf-s-${uid}`;
 const isLight=tone==='light';
 const isMono=tone==='mono';

 return (
  <svg
   width={size}
   height={size}
   viewBox="0 0 64 64"
   fill="none"
   aria-hidden="true"
   className={`${spin?'unfold-mark-spin ':''}${className}`.trim()}
  >
   <defs>
    <linearGradient id={leftId} x1="8" y1="10" x2="42" y2="55" gradientUnits="userSpaceOnUse">
     <stop offset="0%" stopColor={isMono?'#231F20':isLight?'#FFE3E6':'#E63946'}/>
     <stop offset="55%" stopColor={isMono?'#231F20':isLight?'#FFC2C8':'#C41428'}/>
     <stop offset="100%" stopColor={isMono?'#231F20':isLight?'#FF9AA4':'#8B0D1D'}/>
    </linearGradient>
    <linearGradient id={rightId} x1="56" y1="14" x2="26" y2="54" gradientUnits="userSpaceOnUse">
     <stop offset="0%" stopColor={isMono?'#383334':isLight?'#FFF9F7':'#FF7F8A'}/>
     <stop offset="65%" stopColor={isMono?'#231F20':isLight?'#FFD3D7':'#E63946'}/>
     <stop offset="100%" stopColor={isMono?'#1B1718':isLight?'#FF9CA6':'#BA182B'}/>
    </linearGradient>
    <linearGradient id={shadowId} x1="25" y1="42" x2="43" y2="48" gradientUnits="userSpaceOnUse">
     <stop offset="0%" stopColor={isMono?'#000000':'#660713'} stopOpacity="0.38"/>
     <stop offset="100%" stopColor={isMono?'#000000':'#660713'} stopOpacity="0"/>
    </linearGradient>
   </defs>
   {/* Back left heart lobe sweeping into the U cradle */}
   <path
    d="M19.5 9.5C11 9.5 5 16.2 5 25.2C5 37.8 18.8 49.8 29.8 55.2C32 56.3 34.4 55.9 36.2 54.4L44.2 46.8C36.6 46.5 31 41.2 28.4 33.4C26.4 27.3 27.6 19.6 29.3 15.6C27.2 11.7 23.6 9.5 19.5 9.5Z"
    fill={`url(#${leftId})`}
   />
   {/* Fold crease shadow under the overlapping right ribbon */}
   <path
    d="M27.2 42.5C30.4 47.4 36.5 49.5 42.6 46.6L36.2 54.2C32.2 55.2 27.5 52.8 24.4 48.2L27.2 42.5Z"
    fill={`url(#${shadowId})`}
   />
   {/* Front right folded ribbon completing the U + heart */}
   <path
    d="M44.5 9.5C38.4 9.5 33.8 13.4 32.1 18.8C30.4 24.4 31.8 33.2 37.8 38.6C40.7 41.2 41.4 44.3 36.8 47.2C33.1 49.5 27.9 48.5 23.6 45.2C26.2 50.6 30.2 54.9 33.2 55.8C36.2 56.7 41.6 53.3 47.6 47.4C54.6 40.6 59 33.2 59 25.2C59 16.2 53 9.5 44.5 9.5Z"
    fill={`url(#${rightId})`}
   />
  </svg>
 );
}

/*
 * 봇에게 보여주는 책 상세. 내용은 /book/[isbn13]과 같은 페이지이고, 다른 점은 이 폴더에 loading.jsx가 없는 것뿐이다.
 * loading.jsx가 있으면 내용이 <div hidden>에 담겨 와서 JS로 옮겨지는데, loading.jsx는 봇에게만 끌 수 없어서 경로를 나눴다.
 * proxy.js가 봇의 /book/... 요청을 여기로 연결한다 (주소는 그대로). 이 주소로 직접 들어오면 404.
 */
export { default, generateMetadata } from '../../../book/[isbn13]/page';

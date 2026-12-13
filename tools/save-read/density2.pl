use strict; use warnings; use POSIX qw(floor);
my (%sx,%sy); open my $s,"<","systems.tsv" or die; while(<$s>){chomp;s/\r//;my($n,$x,$y)=split /\t/;$sx{$n}=$x;$sy{$n}=$y;} close $s;
my @w; open my $m,"<","markets.tsv" or die; while(<$m>){chomp;s/\r//;my($f,$n,$sz,$x,$y,$st,$sys,$acc)=split /\t/,$_,-1; next unless $f eq "threat"; push @w,{n=>$n,sys=>$sys,sz=>$sz,st=>$st,acc=>$acc,x=>$sx{$sys},y=>$sy{$sys}};} close $m;
my @d; for my $a (@w){ my $d=$a->{st}; for my $b (@w){ next if $a==$b; my $ly=sqrt(($a->{x}-$b->{x})**2+($a->{y}-$b->{y})**2)/2000; next if $ly>20; $d+=$b->{st}/(1+($ly/10)**2);} push @d,$d; }
my @s=sort{$a<=>$b}@d; my $med=$s[@s/2];
sub cl { my($v,$a,$b)=@_; $v<$a?$a:$v>$b?$b:$v }
my %v = (
 "today (logged)"        => sub { $w[$_[0]]{acc} },
 "loop fixed, -30..+50"  => sub { cl(30*log($d[$_[0]]/(0.6*$med))/log(2),-30,50) },
 "loop fixed, stretched 0..100" => sub { (cl(30*log($d[$_[0]]/(0.6*$med))/log(2),-30,50)+30)/80*100 },
 "0..100, 100 at the median, 30 a halving" => sub { cl(100+30*log($d[$_[0]]/$med)/log(2),0,100) },
);
for my $k ("today (logged)","loop fixed, -30..+50","loop fixed, stretched 0..100","0..100, 100 at the median, 30 a halving"){
  my $f=$v{$k}; my @a=map{$f->($_)}0..$#w; my @sa=sort{$a<=>$b}@a; my ($short,$held)=(0,0);
  for my $i (0..$#w){ my $u=floor($a[$i]/10+1e-6)+5; $u=0 if $u<0; $short++ if $u<$w[$i]{sz}; }
  printf "%-42s min %4.0f  q1 %4.0f  median %4.0f  q3 %4.0f  max %4.0f | worlds importing fewer units than their size: %d of %d\n",$k,$sa[0],$sa[@sa/4],$sa[@sa/2],$sa[3*@sa/4],$sa[-1],$short,scalar @w;
  my @row; for my $name ("Ismara","Alpha Rotanna III","Thalos","Clarissa","Kydoimos","Eris","Megaron","Beta Piscum I","Basilisk"){ my ($i)=grep{$w[$_]{n} eq $name}0..$#w; push @row,sprintf("%s %.0f",$name,$a[$i]); } print "    ",join("; ",@row),"\n";
}
printf "median density (no shipping weighting) %.0f\n",$med;
